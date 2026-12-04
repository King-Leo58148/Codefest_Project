package com.codewithlouis.codefest_project.repository;

import com.codewithlouis.codefest_project.model.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface UserRepository extends JpaRepository<User, Integer> {

    java.util.List<User> findByGhanaCardStatus(com.codewithlouis.codefest_project.model.GhanaCardStatus status);

    Optional<User> findByEmail(String email);
    Optional<User> findByEmailIgnoreCase(String email);
}
