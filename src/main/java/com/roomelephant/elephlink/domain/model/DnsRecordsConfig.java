package com.roomelephant.elephlink.domain.model;

import java.time.Duration;
import java.util.List;

public record DnsRecordsConfig(
    List<String> records,
    Duration timeout,
    Duration refreshInterval
) {
}
