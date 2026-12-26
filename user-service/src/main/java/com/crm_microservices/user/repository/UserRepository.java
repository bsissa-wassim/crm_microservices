package com.crm_microservices.user.repository;

import com.crm_microservices.user.model.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface UserRepository extends JpaRepository<User, UUID> {
    @Query(value = "SELECT EXISTS (SELECT 1 FROM users WHERE role = 'ADMIN')", nativeQuery = true)
    boolean existsAdminIncludingDeleted();

    @Query(value = "SELECT EXISTS (SELECT 1 FROM users WHERE username = :username)", nativeQuery = true)
    boolean existsByUsernameIncludingDeleted(@Param("username") String username);

    Optional<User> findByEmail(String email);

    Optional<User> findByUsername(String username);

    Boolean existsByEmail(String email);

    Boolean existsByUsername(String username);

    List<User> findAllByDeletedAtIsNotNull();

    @Query("SELECT u FROM User u")
    List<User> findAllIncludingDeleted();
}
