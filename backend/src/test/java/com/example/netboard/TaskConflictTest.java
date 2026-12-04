package com.example.netboard;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Optimistic locking under concurrent and stale writes. */
class TaskConflictTest extends ApiTestSupport {

    @Test
    void concurrentPatchesOnSameVersionYieldExactlyOneWinner() throws Exception {
        String token = adminToken();
        String taskId = createTask(token, "并发更新任务");

        int attempts = 12;
        ExecutorService pool = Executors.newFixedThreadPool(attempts);
        CountDownLatch start = new CountDownLatch(1);
        List<Callable<Integer>> tasks = new ArrayList<>();
        for (int i = 0; i < attempts; i++) {
            final String newTitle = "并发标题-" + i;
            tasks.add(() -> {
                start.await();
                return mvc.perform(patch("/api/tasks/" + taskId)
                                .header("Authorization", bearer(token))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(json(Map.of("expectedVersion", 1,
                                        "changes", Map.of("title", newTitle)))))
                        .andReturn().getResponse().getStatus();
            });
        }
        List<Future<Integer>> futures = new ArrayList<>();
        for (Callable<Integer> task : tasks) {
            futures.add(pool.submit(task));
        }
        start.countDown();

        int success = 0;
        int conflict = 0;
        for (Future<Integer> future : futures) {
            int code = future.get();
            if (code == 200) {
                success++;
            } else if (code == 409) {
                conflict++;
            }
        }
        pool.shutdownNow();

        org.assertj.core.api.Assertions.assertThat(success).isEqualTo(1);
        org.assertj.core.api.Assertions.assertThat(conflict).isEqualTo(attempts - 1);
        org.assertj.core.api.Assertions.assertThat(getTaskJson(token, taskId).path("version").asLong())
                .isEqualTo(2);
    }

    @Test
    void sequentialUpdatesThenStaleWritesAllConflict() throws Exception {
        String token = adminToken();
        String taskId = createTask(token, "顺序更新任务");

        for (int round = 2; round <= 6; round++) {
            int expected = round - 1;
            mvc.perform(patch("/api/tasks/" + taskId)
                            .header("Authorization", bearer(token))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(json(Map.of("expectedVersion", expected,
                                    "changes", Map.of("progress", expected * 10)))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.task.version").value(round));
        }

        for (int stale = 0; stale < 5; stale++) {
            mvc.perform(patch("/api/tasks/" + taskId)
                            .header("Authorization", bearer(token))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(json(Map.of("expectedVersion", 1,
                                    "changes", Map.of("title", "过期写入-" + stale)))))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.code").value("VERSION_CONFLICT"))
                    .andExpect(jsonPath("$.details.currentTask.version").value(6));
        }
    }

    @Test
    void concurrentMemberProgressUpdatesAlsoConflict() throws Exception {
        String adminToken = adminToken();
        String memberToken = memberToken();
        String taskId = createTask(adminToken, "成员并发任务", memberId);

        ExecutorService pool = Executors.newFixedThreadPool(6);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Integer>> futures = new ArrayList<>();
        for (int i = 1; i <= 6; i++) {
            final int progress = i * 10;
            futures.add(pool.submit(() -> {
                start.await();
                return mvc.perform(patch("/api/tasks/" + taskId)
                                .header("Authorization", bearer(memberToken))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(json(Map.of("expectedVersion", 1,
                                        "changes", Map.of("progress", progress)))))
                        .andReturn().getResponse().getStatus();
            }));
        }
        start.countDown();
        int success = 0;
        for (Future<Integer> future : futures) {
            int code = future.get();
            if (code == 200) {
                success++;
            } else {
                org.assertj.core.api.Assertions.assertThat(code).isEqualTo(409);
            }
        }
        pool.shutdownNow();
        org.assertj.core.api.Assertions.assertThat(success).isEqualTo(1);
    }
}