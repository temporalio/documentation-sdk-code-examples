package io.temporal.docs.designpatterns.parallelexecution;

/** The outcome of processing one item: an output on success, an error message on failure. */
public record Result(String item, String output, String error) {
  public static Result succeeded(String item, String output) {
    return new Result(item, output, null);
  }

  public static Result failed(String item, String error) {
    return new Result(item, null, error);
  }
}
