package io.temporal.docs.designpatterns.entityworkflow;

import java.util.Optional;

// userId is always set; state is empty for the original caller and
// carries state across Continue-As-New.
public record UserAccountInput(String userId, Optional<UserState> state) {}
