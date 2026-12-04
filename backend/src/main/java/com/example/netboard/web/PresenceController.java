package com.example.netboard.web;

import com.example.netboard.dto.PresenceResponse;
import com.example.netboard.ws.BoardEventHub;
import com.example.netboard.ws.PresencePayload;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/presence")
public class PresenceController {

    private final BoardEventHub hub;

    public PresenceController(BoardEventHub hub) {
        this.hub = hub;
    }

    @GetMapping
    public PresenceResponse presence() {
        PresencePayload presence = hub.presence();
        List<PresenceResponse.Member> members = presence.members().stream()
                .map(member -> new PresenceResponse.Member(member.nickname(), member.role(),
                        member.connectedAt()))
                .toList();
        return new PresenceResponse(presence.onlineCount(), members, hub.currentBoardSeq());
    }
}