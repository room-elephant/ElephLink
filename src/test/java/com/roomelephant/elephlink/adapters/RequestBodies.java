package com.roomelephant.elephlink.adapters;

import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.Flow;

/**
 * Reads the body of an {@link HttpRequest} captured in a test.
 */
public final class RequestBodies {
  private RequestBodies() {
  }

  /**
   * Returns the request's body as text, or an empty string if it has none.
   */
  public static String bodyOf(HttpRequest request) {
    return request.bodyPublisher().map(RequestBodies::read).orElse("");
  }

  private static String read(HttpRequest.BodyPublisher publisher) {
    HttpResponse.BodySubscriber<String> subscriber = HttpResponse.BodySubscribers.ofString(StandardCharsets.UTF_8);
    publisher.subscribe(new Flow.Subscriber<>() {
      @Override
      public void onSubscribe(Flow.Subscription subscription) {
        subscriber.onSubscribe(subscription);
      }

      @Override
      public void onNext(ByteBuffer item) {
        subscriber.onNext(List.of(item));
      }

      @Override
      public void onError(Throwable throwable) {
        subscriber.onError(throwable);
      }

      @Override
      public void onComplete() {
        subscriber.onComplete();
      }
    });
    return subscriber.getBody().toCompletableFuture().join();
  }
}
