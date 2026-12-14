package com.roomelephant.elephlink.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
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
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class DnsSyncTest {
  private static final String A = "a.example.com";
  private static final String B = "b.example.com";
  private static final DnsRecord RECORD_A = new DnsRecord("id-a", A, "1.1.1.1");
  private static final DnsRecord RECORD_B = new DnsRecord("id-b", B, "1.1.1.1");

  @Mock
  private DnsService dnsService;
  @Mock
  private IpService ipService;

  private MutableClock clock;
  private DnsSync dnsSync;

  @BeforeEach
  void setUp() {
    clock = new MutableClock(Instant.parse("2026-01-01T00:00:00Z"));
    DnsRecordsConfig config = new DnsRecordsConfig(List.of(A, B), Duration.ofMinutes(60));
    dnsSync = new DnsSync(config, dnsService, ipService, clock);
  }

  @Test
  void validateRejectsMissingRecord() {
    when(dnsService.getDnsRecord(A)).thenReturn(Optional.of(RECORD_A));
    when(dnsService.getDnsRecord(B)).thenReturn(Optional.empty());

    IllegalArgumentException e = assertThrows(IllegalArgumentException.class, dnsSync::verifyRecords);

    assertEquals("Record 'b.example.com' does not exist. Please create one first.", e.getMessage());
  }

  @Test
  void validatePassesWhenEverythingExists() {
    when(dnsService.getDnsRecord(anyString())).thenReturn(Optional.of(RECORD_A));

    dnsSync.verifyRecords();

    verify(dnsService).getDnsRecord(A);
    verify(dnsService).getDnsRecord(B);
  }

  @Test
  void validatePropagatesRequestFailed() {
    RequestFailedException unreachable = new RequestFailedException("offline");
    when(dnsService.getDnsRecord(A)).thenThrow(unreachable);

    assertSame(unreachable, assertThrows(RequestFailedException.class, dnsSync::verifyRecords));
  }

  @Test
  void firstRunUpdatesRecordsOnOtherIp() {
    givenIp("2.2.2.2");
    givenRecords();
    when(dnsService.updateRecord(any())).thenReturn(true);

    dnsSync.sync();

    verify(dnsService).updateRecord(RECORD_A.withContent("2.2.2.2"));
    verify(dnsService).updateRecord(RECORD_B.withContent("2.2.2.2"));
  }

  @Test
  void recordAlreadyOnIpIsLeftAlone() {
    givenIp("1.1.1.1");
    givenRecords();

    dnsSync.sync();

    verify(dnsService, never()).updateRecord(any());
  }

  @Test
  void sameIpBeforeRefreshSkipsCloudflare() {
    givenIp("1.1.1.1");
    givenRecords();

    dnsSync.sync();
    clock.advance(Duration.ofMinutes(60).minusSeconds(1));
    dnsSync.sync();

    verify(dnsService, times(2)).getDnsRecord(anyString());
  }

  @Test
  void refreshDueAtExactInterval() {
    givenIp("1.1.1.1");
    givenRecords();

    dnsSync.sync();
    clock.advance(Duration.ofMinutes(60));
    dnsSync.sync();

    verify(dnsService, times(4)).getDnsRecord(anyString());
  }

  @Test
  void ipChangeSyncsImmediately() {
    when(ipService.fetchCurrentIp())
        .thenReturn(Optional.of("1.1.1.1"))
        .thenReturn(Optional.of("3.3.3.3"));
    givenRecords();
    when(dnsService.updateRecord(any())).thenReturn(true);

    dnsSync.sync();
    dnsSync.sync();

    verify(dnsService).updateRecord(RECORD_A.withContent("3.3.3.3"));
    verify(dnsService).updateRecord(RECORD_B.withContent("3.3.3.3"));
  }

  @Test
  void successfulUpdateSkipsNextRun() {
    givenIp("2.2.2.2");
    givenRecords();
    when(dnsService.updateRecord(any())).thenReturn(true);

    dnsSync.sync();
    dnsSync.sync();

    verify(dnsService, times(2)).getDnsRecord(anyString());
  }

  @Test
  void failedUpdateRetriesNextRun() {
    givenIp("2.2.2.2");
    givenRecords();
    when(dnsService.updateRecord(any())).thenReturn(false);

    dnsSync.sync();
    dnsSync.sync();

    verify(dnsService, times(4)).updateRecord(any());
  }

  @Test
  void missingRecordRetriesNextRun() {
    givenIp("1.1.1.1");
    when(dnsService.getDnsRecord(A)).thenReturn(Optional.empty());
    when(dnsService.getDnsRecord(B)).thenReturn(Optional.of(RECORD_B));

    dnsSync.sync();
    dnsSync.sync();

    verify(dnsService, times(2)).getDnsRecord(A);
  }

  @Test
  void oneRecordThrowingDoesNotStopOthers() {
    givenIp("2.2.2.2");
    when(dnsService.getDnsRecord(A)).thenThrow(new RequestFailedException("timeout"));
    when(dnsService.getDnsRecord(B)).thenReturn(Optional.of(RECORD_B));
    when(dnsService.updateRecord(any())).thenReturn(true);

    dnsSync.sync();
    dnsSync.sync();

    verify(dnsService, times(2)).updateRecord(RECORD_B.withContent("2.2.2.2"));
  }

  @Test
  void failedIpFetchKeepsState() {
    when(ipService.fetchCurrentIp())
        .thenReturn(Optional.of("1.1.1.1"))
        .thenReturn(Optional.empty())
        .thenReturn(Optional.of("1.1.1.1"));
    givenRecords();

    dnsSync.sync();
    dnsSync.sync();
    dnsSync.sync();

    verify(dnsService, times(2)).getDnsRecord(anyString());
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
