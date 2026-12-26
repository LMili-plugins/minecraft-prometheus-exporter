# minecraft-prometheus-exporter — LMili 适配版

上游：sladkoff/minecraft-prometheus-exporter（commit f0d56db，2025-03-06），
MIT，LICENSE.md 与署名保留原样。本目录是 LMili 适配副本，未推送。

## 改了什么

上游本来就声明了 `folia-supported: true` 并按 `isFoliaCapable()` 给指标
做 Folia 门控（LMili 基于 Folia、同样有 RegionizedServer，所以门控在
LMili 上同样生效，这部分保留不动，只在代码注释里注明）。本次补的是
调度本身——上游在 Folia 声明之下仍用 BukkitScheduler 与
CompletableFuture 公共池：

- 新增调度适配层 `de.sldk.mc.lmili.scheduler`
  （源自 LMili-Plugin-Template universal 抽象，另加 `runAsyncRepeating`）：
  运行时探测 LMili → Folia → Paper → Bukkit；LMili 上全部走统一调度
  `Mili.scheduler()`，禁止自建线程；Folia 走区域调度器，Bukkit/Paper 走
  BukkitScheduler。
- `Metric.collect()`：async 指标改走适配层 async（原
  `CompletableFuture.runAsync` 公共池）；sync 指标改走 global（原
  BukkitScheduler `callSyncMethod`，在 Folia/LMili 上不可用）。
  Future 在任务结束时完成，调度抛错也会完成，不再悬挂。
- `Tps` 的周期轮询改走 global 周期任务，句柄在 disable 时取消
  （原 `scheduleSyncRepeatingTask` + taskId 取消）。
- `src/main/resources/lmili.json`：id `sldk.prometheusexporter`、
  type `plugin`、trust `LOCAL`、mainClass `de.sldk.mc.PrometheusExporter`
  （通用插件声明主类供 LMili 检查）。
- `plugin.yml` 保留 `folia-supported: true`，加 `mili-supported: true`。
- `pom.xml` 加 provided 依赖 lmili-api 26.2-R0.3（paper-api 上游已有）。

## 已知限制

- 非 Folia-capable 的指标（TPS、tick duration、entities、loaded chunks、
  villagers 等世界/区域指标）在 Folia 与 LMili 上按上游门控不启用；
  TPS 轮询任务因此在 LMili 上不会启动——统一调度的轮询也测不出区域
  tick 率。能在 LMili 上跑的是 async 指标（JVM 内存/GC/线程、玩家总数、
  世界大小等）。
- 内嵌 Jetty HTTP 服务自带线程池，这是 HTTP 服务的固有行为，无法也
  不应搬到统一调度上；指标采集本身已全部走适配层。

## 构建

JDK 25 + Maven：`mvn -DskipTests package`；测试 `mvn test`。
验证记录（2026-12-26）：本机 Maven 经代理拉 Central 挂死，改用
kotlinc 2.1.10 + javac 整树验证：1 个 Kotlin + 49 个 Java 源文件对
paper-api 1.20.4 + lmili-api 26.2-R0.3 + Jetty/Prometheus 依赖
`--release 17` 编译通过。单元测试未跑（需 Maven 依赖解析）。
