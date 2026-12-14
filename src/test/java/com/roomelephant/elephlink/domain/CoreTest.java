package com.roomelephant.elephlink.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.roomelephant.elephlink.domain.model.DnsRecord;
import com.roomelephant.elephlink.domain.model.DnsRecordsConfig;
import com.roomelephant.elephlink.domain.model.RequestFailedException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class CoreTest {
  private static final String A = "a.example.com";
  private static final String B = "b.example.com";
  private static final DnsRecord RECORD_A = new DnsRecord("id-a", DnsRecord.Type.A, A, "1.1.1.1", 1);
  private static final DnsRecord RECORD_B = new DnsRecord("id-b", DnsRecord.Type.A, B, "1.1.1.1", 1);

  @Mock
  private DnsService dnsService;
  @Mock
  private IpService ipService;
  @Mock
  private TaskManager taskManager;

  private MutableClock clock;
  private Core core;

  @BeforeEach
  void setUp() {
    clock = new MutableClock(Instant.parse("2026-01-01T00:00:00Z"));
    DnsRecordsConfig config = new DnsRecordsConfig(List.of(A, B), "*/5 * * * *", Duration.ofSeconds(1),
        Duration.ofMinutes(60));
    core = new Core(config, dnsService, ipService, taskManager, clock);
  }

  @Test
  void validateRunsOfflineChecksFirst() {
    when(ipService.init()).thenReturn(false);

    IllegalArgumentException e = assertThrows(IllegalArgumentException.class, core::validateConfigurations);

    assertEquals("Invalid ip service configuration. Add only valid url.", e.getMessage());
    InOrder order = inOrder(taskManager, ipService);
    order.verify(taskManager).validateCronExpression();
    order.verify(ipService).init();
    verifyNoInteractions(dnsService);
  }

  @Test
  void validateCronErrorPropagates() {
    IllegalArgumentException cronError = new IllegalArgumentException("bad cron");
    doThrow(cronError).when(taskManager).validateCronExpression();

    assertSame(cronError, assertThrows(IllegalArgumentException.class, core::validateConfigurations));
    verifyNoInteractions(ipService, dnsService);
  }

  @Test
  void validateRejectsInvalidToken() {
    when(ipService.init()).thenReturn(true);
    when(dnsService.init()).thenReturn(false);

    IllegalArgumentException e = assertThrows(IllegalArgumentException.class, core::validateConfigurations);

    assertEquals("DNS service token is not valid.", e.getMessage());
  }

  @Test
  void validateRejectsMissingRecord() {
    when(ipService.init()).thenReturn(true);
    when(dnsService.init()).thenReturn(true);
    when(dnsService.getDnsRecord(A)).thenReturn(Optional.of(RECORD_A));
    when(dnsService.getDnsRecord(B)).thenReturn(Optional.empty());

    IllegalArgumentException e = assertThrows(IllegalArgumentException.class, core::validateConfigurations);

    assertEquals("Record 'b.example.com' does not exist. Please create one first.", e.getMessage());
  }

  @Test
  void validatePassesWhenEverythingExists() {
    when(ipService.init()).thenReturn(true);
    when(dnsService.init()).thenReturn(true);
    when(dnsService.getDnsRecord(anyString())).thenReturn(Optional.of(RECORD_A));

    core.validateConfigurations();

    verify(dnsService).getDnsRecord(A);
    verify(dnsService).getDnsRecord(B);
  }

  @Test
  void validatePropagatesRequestFailed() {
    RequestFailedException unreachable = new RequestFailedException("offline");
    when(ipService.init()).thenReturn(true);
    when(dnsService.init()).thenThrow(unreachable);

    assertSame(unreachable, assertThrows(RequestFailedException.class, core::validateConfigurations));
  }

  @Test
  void firstRunUpdatesRecordsOnOtherIp() {
    final Runnable task = start();
    givenIp("2.2.2.2");
    givenRecords();
    when(dnsService.updateRecord(any())).thenReturn(true);

    task.run();

    verify(dnsService).updateRecord(RECORD_A.withContent("2.2.2.2"));
    verify(dnsService).updateRecord(RECORD_B.withContent("2.2.2.2"));
  }

  @Test
  void recordAlreadyOnIpIsLeftAlone() {
    final Runnable task = start();
    givenIp("1.1.1.1");
    givenRecords();

    task.run();

    verify(dnsService, never()).updateRecord(any());
  }

  @Test
  void sameIpBeforeRefreshSkipsCloudflare() {
    final Runnable task = start();
    givenIp("1.1.1.1");
    givenRecords();

    task.run();
    clock.advance(Duration.ofMinutes(60).minusSeconds(1));
    task.run();

    verify(dnsService, times(2)).getDnsRecord(anyString());
  }

  @Test
  void refreshDueAtExactInterval() {
    final Runnable task = start();
    givenIp("1.1.1.1");
    givenRecords();

    task.run();
    clock.advance(Duration.ofMinutes(60));
    task.run();

    verify(dnsService, times(4)).getDnsRecord(anyString());
  }

  @Test
  void ipChangeSyncsImmediately() {
    final Runnable task = start();
    when(ipService.fetchCurrentIp())
        .thenReturn(Optional.of("1.1.1.1"))
        .thenReturn(Optional.of("3.3.3.3"));
    givenRecords();
    when(dnsService.updateRecord(any())).thenReturn(true);

    task.run();
    task.run();

    verify(dnsService).updateRecord(RECORD_A.withContent("3.3.3.3"));
    verify(dnsService).updateRecord(RECORD_B.withContent("3.3.3.3"));
  }

  @Test
  void successfulUpdateSkipsNextRun() {
    final Runnable task = start();
    givenIp("2.2.2.2");
    givenRecords();
    when(dnsService.updateRecord(any())).thenReturn(true);

    task.run();
    task.run();

    verify(dnsService, times(2)).getDnsRecord(anyString());
  }

  @Test
  void failedUpdateRetriesNextRun() {
    final Runnable task = start();
    givenIp("2.2.2.2");
    givenRecords();
    when(dnsService.updateRecord(any())).thenReturn(false);

    task.run();
    task.run();

    verify(dnsService, times(4)).updateRecord(any());
  }

  @Test
  void missingRecordRetriesNextRun() {
    final Runnable task = start();
    givenIp("1.1.1.1");
    when(dnsService.getDnsRecord(A)).thenReturn(Optional.empty());
    when(dnsService.getDnsRecord(B)).thenReturn(Optional.of(RECORD_B));

    task.run();
    task.run();

    verify(dnsService, times(2)).getDnsRecord(A);
  }

  @Test
  void oneRecordThrowingDoesNotStopOthers() {
    final Runnable task = start();
    givenIp("2.2.2.2");
    when(dnsService.getDnsRecord(A)).thenThrow(new RequestFailedException("timeout"));
    when(dnsService.getDnsRecord(B)).thenReturn(Optional.of(RECORD_B));
    when(dnsService.updateRecord(any())).thenReturn(true);

    task.run();
    task.run();

    verify(dnsService, times(2)).updateRecord(RECORD_B.withContent("2.2.2.2"));
  }

  @Test
  void failedIpFetchKeepsState() {
    final Runnable task = start();
    when(ipService.fetchCurrentIp())
        .thenReturn(Optional.of("1.1.1.1"))
        .thenReturn(Optional.empty())
        .thenReturn(Optional.of("1.1.1.1"));
    givenRecords();

    task.run();
    task.run();
    task.run();

    verify(dnsService, times(2)).getDnsRecord(anyString());
  }

  private Runnable start() {
    core.start();
    ArgumentCaptor<Runnable> captor = ArgumentCaptor.forClass(Runnable.class);
    verify(taskManager).execute(captor.capture(), eq(0L));
    return captor.getValue();
  }

  private void givenIp(String ip) {
    when(ipService.fetchCurrentIp()).thenReturn(Optional.of(ip));
  }

  private void givenRecords() {
    when(dnsService.getDnsRecord(A)).thenReturn(Optional.of(RECORD_A));
    when(dnsService.getDnsRecord(B)).thenReturn(Optional.of(RECORD_B));
  }

  private static final class MutableClock extends Clock {
    private Instant now;

    MutableClock(Instant now) {
      this.now = now;
    }

    void advance(Duration duration) {
      now = now.plus(duration);
    }

    @Override
    public ZoneId getZone() {
      return ZoneOffset.UTC;
    }

    @Override
    public Clock withZone(ZoneId zone) {
      throw new UnsupportedOperationException();
    }

    @Override
    public Instant instant() {
      return now;
    }
  }
}
