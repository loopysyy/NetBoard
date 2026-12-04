package com.example.netboard.ws;

import java.time.Instant;
import java.util.List;

public record PresencePayload(int onlineCount, List<PresenceMember> members) {

    public record PresenceMember(String nickname, String role, Instant connectedAt) {
    }
}