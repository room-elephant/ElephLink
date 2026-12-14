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
   * @throws RequestFailedException if the provider could not be reached or its answer could not be read.
   * @throws IllegalArgumentException if the provider refused the request, or the name has more than one record.
   */
  Optional<DnsRecord> getDnsRecord(String recordName);

  /**
   * Updates the record with the same identifier to match the given one.
   *
   * @return {@code true} if the provider accepted the update; {@code false} if it refused it.
   * @throws RequestFailedException if the provider could not be reached or its answer could not be read.
   */
  boolean updateRecord(DnsRecord dnsRecord);
}
