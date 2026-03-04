package com.cloudfile.repository;

import com.cloudfile.entity.Share;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ShareRepository extends JpaRepository<Share, Long> {
    Optional<Share> findByShareCode(String shareCode);
    boolean existsByShareCode(String shareCode);
    List<Share> findByUserIdAndIsCancelledFalseOrderByCreatedAtDesc(Long userId);
    // 根据用户ID + 资源ID + 类型 查找未取消的分享
    Optional<Share> findByUserIdAndResourceIdAndShareTypeAndIsCancelledFalse(
            Long userId, Long resourceId, String shareType);
}