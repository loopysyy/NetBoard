package com.example.netboard.repository;

import com.example.netboard.domain.BoardStateEntity;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.util.Optional;

public interface BoardStateRepository extends JpaRepository<BoardStateEntity, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select b from BoardStateEntity b where b.id = 1")
    Optional<BoardStateEntity> lockSingleton();
}