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
package com.childrengreens.distributedlock.executor;

import com.childrengreens.distributedlock.annotation.LockType;
import com.childrengreens.distributedlock.core.DistributedLockExecutor;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

public final class LockIntegrationTestSupport {
    private LockIntegrationTestSupport() {
    }

    public static void assertMutualExclusion(DistributedLockExecutor first,
                                             DistributedLockExecutor second,
                                             String key) throws Exception {
        assertMutualExclusion(first, second, key, 5);
    }

    public static void assertMutualExclusion(DistributedLockExecutor first,
                                             DistributedLockExecutor second,
                                             String key,
                                             long leaseSeconds) throws Exception {
        ExecutorService worker = Executors.newSingleThreadExecutor();
        boolean firstLocked = false;
        long leaseMillis = TimeUnit.SECONDS.toMillis(leaseSeconds);
        try {
            firstLocked = first.tryLock(key, LockType.REENTRANT, 1000, leaseMillis, TimeUnit.MILLISECONDS);
            assertThat(firstLocked).isTrue();

            Future<Boolean> blockedAttempt = worker.submit(
                    () -> second.tryLock(key, LockType.REENTRANT, 250, leaseMillis, TimeUnit.MILLISECONDS));
            assertThat(blockedAttempt.get(5, TimeUnit.SECONDS)).isFalse();

            first.unlock(key, LockType.REENTRANT);
            firstLocked = false;

            Future<Boolean> acquiredAfterRelease = worker.submit(() -> {
                boolean acquired = second.tryLock(key, LockType.REENTRANT, 2000, leaseMillis, TimeUnit.MILLISECONDS);
                if (acquired) {
                    second.unlock(key, LockType.REENTRANT);
                }
                return acquired;
            });
            assertThat(acquiredAfterRelease.get(5, TimeUnit.SECONDS)).isTrue();
        } finally {
            if (firstLocked) {
                first.unlock(key, LockType.REENTRANT);
            }
            worker.shutdownNow();
        }
    }
}
