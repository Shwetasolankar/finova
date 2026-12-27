package com.finova.auth.repository;

import com.finova.auth.entity.LoginActivity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface LoginActivityRepository extends JpaRepository<LoginActivity, Long> {

    /** Newest first. Used for the "login history" screen. */
    Page<LoginActivity> findByUserIdOrderByCreatedAtDescIdDesc(Long userId, Pageable pageable);
}
