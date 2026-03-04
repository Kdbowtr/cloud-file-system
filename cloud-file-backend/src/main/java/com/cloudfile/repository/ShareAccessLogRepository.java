package com.cloudfile.repository;

import com.cloudfile.entity.ShareAccessLog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface ShareAccessLogRepository extends JpaRepository<ShareAccessLog, Long> {
}