package com.roomelephant.elephlink.adapters;

import java.net.http.HttpClient;

public class SharedHttpClient {
  private static final HttpClient client = HttpClient.newHttpClient();

  private SharedHttpClient() {
  }

  public static HttpClient getClient() {
    return client;
  }

}
