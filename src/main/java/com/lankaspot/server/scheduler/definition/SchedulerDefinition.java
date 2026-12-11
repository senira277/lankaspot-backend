package com.lankaspot.server.scheduler.definition;

public interface SchedulerDefinition {
    String getSchedulerName();

    String getCronExpression();

    void execute();
}

