package io.temporal.docs.designpatterns.entityworkflow;

/** The entity's state, carried across Continue-As-New. Times are epoch milliseconds. */
public class UserState {
  private String status;
  private ProfileData profile;
  private String pendingEmail;
  private long createdAt;
  private long updatedAt;
  private long deletedAt;

  public String getStatus() {
    return status;
  }

  public void setStatus(String status) {
    this.status = status;
  }

  public ProfileData getProfile() {
    return profile;
  }

  public void setProfile(ProfileData profile) {
    this.profile = profile;
  }

  public String getPendingEmail() {
    return pendingEmail;
  }

  public void setPendingEmail(String pendingEmail) {
    this.pendingEmail = pendingEmail;
  }

  public long getCreatedAt() {
    return createdAt;
  }

  public void setCreatedAt(long createdAt) {
    this.createdAt = createdAt;
  }

  public long getUpdatedAt() {
    return updatedAt;
  }

  public void setUpdatedAt(long updatedAt) {
    this.updatedAt = updatedAt;
  }

  public long getDeletedAt() {
    return deletedAt;
  }

  public void setDeletedAt(long deletedAt) {
    this.deletedAt = deletedAt;
  }
}
