package com.cloudfile.repository;

import com.cloudfile.entity.BatchShareItem;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface BatchShareItemRepository extends JpaRepository<BatchShareItem, Long> {
    List<BatchShareItem> findByShareId(Long shareId);
}
