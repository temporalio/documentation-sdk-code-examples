package io.temporal.docs.designpatterns.continueasnew;

/** One item from the data source. */
public class Record {
  private String id;

  public Record() {}

  public Record(String id) {
    this.id = id;
  }

  public String getId() {
    return id;
  }

  public void setId(String id) {
    this.id = id;
  }
}
