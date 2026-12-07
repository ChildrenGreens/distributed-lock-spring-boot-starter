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
package com.childrengreens.distributedlock.executor.zookeeper;

import com.childrengreens.distributedlock.annotation.LockType;
import org.apache.curator.framework.CuratorFramework;
import org.apache.curator.framework.CuratorFrameworkFactory;
import org.apache.curator.retry.ExponentialBackoffRetry;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import java.lang.reflect.Method;
import java.util.concurrent.TimeUnit;

import static com.childrengreens.distributedlock.executor.LockIntegrationTestSupport.assertMutualExclusion;
import static org.assertj.core.api.Assertions.assertThat;

@Testcontainers(disabledWithoutDocker = true)
class ZookeeperDistributedLockExecutorIntegrationTest {
    @Container
    private static final GenericContainer<?> ZOOKEEPER = new GenericContainer<>(
            DockerImageName.parse("zookeeper:3.9.4"))
            .withExposedPorts(2181)
            .waitingFor(Wait.forLogMessage(".*binding to port .*2181.*\\n", 1));

    private static CuratorFramework firstClient;
    private static CuratorFramework secondClient;
    private static ZookeeperDistributedLockExecutor executor;

    @BeforeAll
    static void setUpClients() throws Exception {
        firstClient = createClient();
        secondClient = createClient();
        executor = new ZookeeperDistributedLockExecutor(firstClient);
    }

    @AfterAll
    static void tearDownClients() throws Exception {
        if (firstClient != null) {
            firstClient.close();
        }
        if (secondClient != null) {
            secondClient.close();
        }
    }

    @Test
    void coordinatesLocksAcrossIndependentZookeeperClients() throws Exception {
        assertMutualExclusion(
                new ZookeeperDistributedLockExecutor(firstClient),
                new ZookeeperDistributedLockExecutor(secondClient),
                "integration:zookeeper:lock",
                0);
    }

    @Test
    void tryLockAndUnlockReentrant() throws Exception {
        boolean acquired = executor.tryLock("order:1", LockType.REENTRANT, 1, 0, TimeUnit.SECONDS);

        assertThat(acquired).isTrue();
        executor.unlock("order:1", LockType.REENTRANT);
    }

    @Test
    void tryLockReadWriteLocks() throws Exception {
        boolean readAcquired = executor.tryLock("catalog:1", LockType.READ, 1, 0, TimeUnit.SECONDS);
        boolean writeAcquired = executor.tryLock("catalog:2", LockType.WRITE, 1, 0, TimeUnit.SECONDS);

        assertThat(readAcquired).isTrue();
        assertThat(writeAcquired).isTrue();
        executor.unlock("catalog:1", LockType.READ);
        executor.unlock("catalog:2", LockType.WRITE);
    }

    @Test
    void unlockWithoutLockIsNoop() throws Exception {
        executor.unlock("missing", LockType.REENTRANT);
    }

    @Test
    void normalizePathReplacesColonAndAddsSlash() throws Exception {
        Method normalize = ZookeeperDistributedLockExecutor.class.getDeclaredMethod("normalizePath", String.class);
        normalize.setAccessible(true);

        String normalized = (String) normalize.invoke(executor, "app:lock");

        assertThat(normalized).isEqualTo("/app/lock");
    }

    private static CuratorFramework createClient() throws Exception {
        String connectString = ZOOKEEPER.getHost() + ":" + ZOOKEEPER.getMappedPort(2181);
        CuratorFramework client = CuratorFrameworkFactory.newClient(
                connectString, new ExponentialBackoffRetry(100, 3));
        client.start();
        if (!client.blockUntilConnected(10, TimeUnit.SECONDS)) {
            client.close();
            throw new IllegalStateException("Failed to connect to the Zookeeper test container");
        }
        return client;
    }
}
