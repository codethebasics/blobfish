package io.sector7.blobfish.repository;

import io.sector7.blobfish.domain.Activity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface ActivityRepository extends JpaRepository<Activity, UUID> {

    boolean existsByAgentIdAndEventId(UUID agentId, String eventId);

    @Query("select a.type as type, count(a) as total from Activity a "
            + "where a.agentId = :agentId and a.occurredAt >= :from and a.occurredAt < :to "
            + "group by a.type")
    List<ActivityTypeCount> countByAgentIdAndOccurredAtBetweenGroupedByType(UUID agentId, Instant from, Instant to);

    @Query("select a.type as type, count(a) as total from Activity a "
            + "where a.agentId in :agentIds and a.occurredAt >= :from and a.occurredAt < :to "
            + "group by a.type")
    List<ActivityTypeCount> countByAgentIdInAndOccurredAtBetweenGroupedByType(List<UUID> agentIds, Instant from, Instant to);

    interface ActivityTypeCount {
        String getType();

        long getTotal();
    }
}
