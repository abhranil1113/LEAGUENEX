package com.leaguenex.identity.application;

import java.util.UUID;

public interface PasswordResetTokenDelivery {
    void deliver(UUID userId, String email, String rawToken);
}
