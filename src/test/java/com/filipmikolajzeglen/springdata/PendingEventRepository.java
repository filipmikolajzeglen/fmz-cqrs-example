package com.filipmikolajzeglen.springdata;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface PendingEventRepository extends JpaRepository<PendingEvent, UUID>
{
}
