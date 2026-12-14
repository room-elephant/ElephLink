package com.roomelephant.elephlink.domain;

import java.util.Optional;

/**
 * Finds the external IP address of the network this application runs in.
 */
public interface IpService {
  /**
   * Asks the configured IP services, in order, for the external IP address.
   *
   * @return the first valid address returned, or an empty {@link Optional} if no service returned one.
   */
  Optional<String> fetchCurrentIp();
}
