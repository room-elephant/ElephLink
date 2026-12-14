package com.roomelephant.elephlink.domain;

import com.roomelephant.elephlink.domain.model.DnsRecord;
import com.roomelephant.elephlink.domain.model.RequestFailedException;
import java.util.Optional;

/**
 * Reads and updates DNS records on a DNS provider.
 */
public interface DnsService {
  /**
   * Finds the record with the given fully qualified name, such as {@code home.example.com}.
   *
   * @return the record, or an empty {@link Optional} if no record has that name.
   * @throws RequestFailedException if the request failed in a way that may pass on a later attempt.
   * @throws IllegalArgumentException if the provider refused the request or the credentials, or the name has more
   *         than one record.
   */
  Optional<DnsRecord> getDnsRecord(String recordName);

  /**
   * Points the record with the given record's identifier at the given record's content. Other fields of the record
   * are left as they are on the provider.
   *
   * @return {@code true} if the provider accepted the update; {@code false} if it refused it.
   * @throws RequestFailedException if the request failed in a way that may pass on a later attempt.
   * @throws IllegalArgumentException if the provider refused the credentials.
   */
  boolean updateRecord(DnsRecord dnsRecord);
}
