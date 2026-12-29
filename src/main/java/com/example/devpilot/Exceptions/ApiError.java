package com.example.devpilot.Exceptions;

import java.time.LocalDateTime;

public record ApiError(
        int status,
        String message,
        LocalDateTime timeStamp
) {
}
