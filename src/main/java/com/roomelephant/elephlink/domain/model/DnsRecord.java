package com.roomelephant.elephlink.domain.model;

/**
 * A DNS record as the domain sees it.
 *
 * @param id      the DNS provider's handle for this record, opaque to the domain.
 * @param name    the fully qualified name, such as {@code home.example.com}.
 * @param content the IP address the record points to.
 */
public record DnsRecord(
    String id,
    String name,
    String content
) {

  /**
   * Returns a copy of this record pointing at another content (IP address).
   */
  public DnsRecord withContent(String newContent) {
    return new DnsRecord(id, name, newContent);
  }
}
