package com.velora.backend.dto.project;

/** A person who may be assigned as a supervisor, with the number of live projects they carry. */
public record SupervisorOptionResponse(Long userId, String name, String email, long liveProjectsAsPrimary, long liveProjectsAsAdditional) {
}
