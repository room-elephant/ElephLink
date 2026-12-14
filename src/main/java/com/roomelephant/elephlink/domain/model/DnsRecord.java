package com.roomelephant.elephlink.domain.model;

public record DnsRecord(
    String id,
    Type type,
    String name,
    String content,
    int ttl
) {

  /**
   * Returns a copy of this record pointing at another content (IP address).
   */
  public DnsRecord withContent(String newContent) {
    return new DnsRecord(id, type, name, newContent, ttl);
  }

  public enum Type { A }
}
