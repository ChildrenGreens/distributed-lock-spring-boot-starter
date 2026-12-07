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
package com.childrengreens.distributedlock.executor.etcd;

import com.childrengreens.distributedlock.annotation.LockType;
import io.etcd.jetcd.Client;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static com.childrengreens.distributedlock.executor.LockIntegrationTestSupport.assertMutualExclusion;
import static org.assertj.core.api.Assertions.assertThat;

@Testcontainers(disabledWithoutDocker = true)
class EtcdDistributedLockExecutorIntegrationTest {
    @Container
    private static final GenericContainer<?> ETCD = new GenericContainer<>(
            DockerImageName.parse("gcr.io/etcd-development/etcd:v3.6.0"))
            .withExposedPorts(2379)
            .withCommand(
                    "/usr/local/bin/etcd",
                    "--name=integration-test",
                    "--data-dir=/etcd-data",
                    "--listen-client-urls=http://0.0.0.0:2379",
                    "--advertise-client-urls=http://0.0.0.0:2379",
                    "--listen-peer-urls=http://0.0.0.0:2380")
            .waitingFor(Wait.forListeningPort());

    private static Client firstClient;
    private static Client secondClient;

    @BeforeAll
    static void setUpClients() {
        String endpoint = "http://" + ETCD.getHost() + ":" + ETCD.getMappedPort(2379);
        firstClient = Client.builder().endpoints(endpoint).build();
        secondClient = Client.builder().endpoints(endpoint).build();
    }

    @AfterAll
    static void tearDownClients() {
        if (firstClient != null) {
            firstClient.close();
        }
        if (secondClient != null) {
            secondClient.close();
        }
    }

    @Test
    void coordinatesLocksAcrossIndependentEtcdClients() throws Exception {
        assertMutualExclusion(
                new EtcdDistributedLockExecutor(firstClient),
                new EtcdDistributedLockExecutor(secondClient),
                "integration-etcd-lock");
    }

    @Test
    void keepsLockAliveBeyondConfiguredLeaseTime() throws Exception {
        String key = "integration-etcd-keep-alive";
        EtcdDistributedLockExecutor first = new EtcdDistributedLockExecutor(firstClient);
        EtcdDistributedLockExecutor second = new EtcdDistributedLockExecutor(secondClient);
        ExecutorService worker = Executors.newSingleThreadExecutor();
        boolean firstLocked = false;
        try {
            firstLocked = first.tryLock(key, LockType.REENTRANT, 1, 1, TimeUnit.SECONDS);
            assertThat(firstLocked).isTrue();

            Future<Boolean> attemptAfterLease = worker.submit(
                    () -> second.tryLock(key, LockType.REENTRANT, 1500, 1, TimeUnit.MILLISECONDS));

            assertThat(attemptAfterLease.get(5, TimeUnit.SECONDS)).isFalse();
        } finally {
            if (firstLocked) {
                first.unlock(key, LockType.REENTRANT);
            }
            worker.shutdownNow();
        }
    }
}
