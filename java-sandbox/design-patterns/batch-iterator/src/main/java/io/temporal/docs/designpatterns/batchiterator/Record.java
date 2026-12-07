package io.temporal.docs.designpatterns.batchiterator;

/** One item in the record set. */
public class Record {
  public String id;

  public Record() {}

  public Record(String id) {
    this.id = id;
  }
}
