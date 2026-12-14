package com.roomelephant.elephlink.domain.model;

import java.net.URI;
import java.time.Duration;
import java.util.List;

public record IpServiceConfig(
    List<URI> services,
    Duration timeout
) {
}
