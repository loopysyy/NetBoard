package com.example.netboard.dto;

import java.time.Instant;
import java.util.List;

public record PresenceResponse(int onlineCount, List<Member> members, long boardSeq) {

    public record Member(String nickname, String role, Instant connectedAt) {
    }
}