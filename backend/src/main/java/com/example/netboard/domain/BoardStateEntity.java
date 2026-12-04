package com.example.netboard.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Single-row table (id = 1) that owns the board sequence. Every successful write takes a
 * pessimistic row lock before doing work, then increments the sequence inside the same
 * transaction, so sequence order equals commit order.
 */
@Entity
@Table(name = "board_state")
public class BoardStateEntity {

    @Id
    @Column(name = "id", nullable = false)
    private Long id;

    @Column(name = "board_seq", nullable = false)
    private long boardSeq;

    protected BoardStateEntity() {
        // JPA
    }

    public Long getId() {
        return id;
    }

    public long getBoardSeq() {
        return boardSeq;
    }

    public void setBoardSeq(long boardSeq) {
        this.boardSeq = boardSeq;
    }
}