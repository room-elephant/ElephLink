package com.roomelephant.elephlink.domain;

import java.util.Optional;

/**
 * Finds the external IPv4 address of the network this application runs in.
 */
public interface IpService {
  /**
   * Looks up the current external IPv4 address.
   *
   * @return the address, or an empty {@link Optional} if it could not be found.
   */
  Optional<String> fetchCurrentIp();
}
