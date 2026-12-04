package com.example.netboard.repository;

import com.example.netboard.domain.UserEntity;
import com.example.netboard.domain.UserRole;
import com.example.netboard.domain.UserStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface UserRepository extends JpaRepository<UserEntity, String> {

    /** Username uniqueness is case-insensitive; the stored value keeps its original casing. */
    @Query("select u from UserEntity u where lower(u.username) = lower(:username)")
    Optional<UserEntity> findByUsernameIgnoreCase(@Param("username") String username);

    @Query("select count(u) > 0 from UserEntity u where lower(u.username) = lower(:username)")
    boolean existsByUsernameIgnoreCase(@Param("username") String username);

    boolean existsByRoleAndStatus(UserRole role, UserStatus status);

    long countByRoleAndStatus(UserRole role, UserStatus status);

    long countByRoleAndStatusAndIdNot(UserRole role, UserStatus status, String id);

    long countByStatus(UserStatus status);

    List<UserEntity> findAllByOrderByCreatedAtAsc();
}