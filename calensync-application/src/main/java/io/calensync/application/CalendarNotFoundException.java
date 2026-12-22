package io.calensync.application;

import io.calensync.domain.model.DatasetKey;
import io.calensync.domain.model.TenantId;

public class CalendarNotFoundException extends RuntimeException {
    public CalendarNotFoundException(TenantId tenantId, DatasetKey datasetKey) {
        super("No active calendar revision found for tenant=" + tenantId + ", dataset=" + datasetKey);
    }
}
