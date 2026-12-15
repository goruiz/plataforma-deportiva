package com.platform.backend.modules.billing.domain.enums;

/** What the platform owner can force on an organization's plan, over what its dates say. */
public enum AccessOverride {

    /** Nothing forced: the dates rule. */
    NONE,

    FORCE_PRO,

    FORCE_FREE
}
