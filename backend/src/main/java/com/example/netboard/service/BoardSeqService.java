package com.example.netboard.service;

import com.example.netboard.domain.BoardStateEntity;
import com.example.netboard.repository.BoardStateRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Owns the monotonically increasing board sequence. Every write takes the row lock first, so
 * concurrent mutations are serialized and the sequence order equals the commit order. That is
 * what lets clients use boardSeq gaps to detect missed events.
 */
@Service
public class BoardSeqService {

    private final BoardStateRepository boardStateRepository;

    public BoardSeqService(BoardStateRepository boardStateRepository) {
        this.boardStateRepository = boardStateRepository;
    }

    /**
     * Must run inside the caller's write transaction (MANDATORY) so the lock is held until
     * commit and the new sequence becomes visible together with the task change.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public long nextSequence() {
        BoardStateEntity state = boardStateRepository.lockSingleton()
                .orElseThrow(() -> new IllegalStateException("board_state singleton row is missing"));
        long next = state.getBoardSeq() + 1;
        state.setBoardSeq(next);
        boardStateRepository.save(state);
        return next;
    }

    @Transactional(readOnly = true)
    public long currentSequence() {
        return boardStateRepository.findById(1L)
                .map(BoardStateEntity::getBoardSeq)
                .orElse(0L);
    }
}