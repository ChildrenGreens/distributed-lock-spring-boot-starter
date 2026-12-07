/*
 * Copyright 2012-2025 the original author or authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.childrengreens.distributedlock.annotation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.util.concurrent.TimeUnit;

/**
 * Marks a method that should be executed under a distributed lock.
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface DistributedLock {
    /**
     * SpEL expression for the lock key. Empty means "use default key".
     */
    String key() default "";

    /**
     * Optional prefix for the lock key. Empty means "use global prefix".
     */
    String prefix() default "";

    /**
     * Time to wait for the lock before failing. Negative means "wait indefinitely".
     */
    long waitTime() default 0;

    /**
     * Redisson uses a fixed lease for positive values and its watchdog otherwise.
     * ZooKeeper uses a session-bound lock and rejects positive values.
     * Etcd renews the lease while waiting and holding the lock. Non-positive
     * values select its default 30-second lease.
     */
    long leaseTime() default -1;

    /**
     * Time unit for waitTime and leaseTime.
     */
    TimeUnit timeUnit() default TimeUnit.SECONDS;

    /**
     * Lock implementation type.
     */
    LockType lockType() default LockType.REENTRANT;
}
