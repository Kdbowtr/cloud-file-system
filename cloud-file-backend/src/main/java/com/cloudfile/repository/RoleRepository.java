package com.cloudfile.repository;

import com.cloudfile.entity.Role;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface RoleRepository extends JpaRepository<Role, Long> {

    // 根据角色名查询
    Optional<Role> findByName(String name);
}