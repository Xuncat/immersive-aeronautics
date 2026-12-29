# 舱内航程实机检查

这是开发客户端探针，只有指定 init 脚本时才编译，位于发布 JAR 已排除的 `gametest` 包下。自动建造主船和两个助推器，主船每罐加注 50,000 mB，调用真实发射流程往返月球。抵达月面核对 8∶1 映射和每罐剩余 26,000 mB。抽出推进剂，离座、拆船并在原处重组，核对精确发射台地址后装回推进剂。测试返航燃料不足时拒绝出发、补给后正常返航，最终核对每罐剩余 2,000 mB。截图可检查登月时的空手手臂、返航时的手持物和原视角恢复。

先准备一个**独立的创造模式测试世界副本**，放在 `run/cabin-smoke/saves/cabin-flight`，不要使用玩家正在玩的世界。探针在主世界 `(1200,192,1200)` 建造试验设施，需要该区域为空。当前本机测试从 `run/p19client/saves/base19` 复制。测试启动后自动运行并退出。

```powershell
./gradlew.bat --offline -I tools/flight-smoke/probe.init.gradle runClient --console=plain
```

每次复测使用新的目录和存档副本，可用 `-Pflight_smoke_dir=run/cabin-smoke-verify` 指定目录。加 `-Pflight_smoke_skip=true` 测试 Esc、长按重复、暂停菜单以及跨维度后仍保持舱内。

加 `-Pflight_smoke_fallback=true` 可在验证原地重组后清除测试船的返航地址，模拟旧存档。探针会在月面坐标乘 8 的位置建造高架平台，检查无记录返航的坐标、落地高度和余量。

加 `-Pflight_smoke_wait=true` 可在第一次月面进场时将服务端就绪标记保持为 false 640 刻，超过旧的 600 刻超时后断言航程时钟仍为零，再释放标记继续往返。这是对服务端等待条件的故障注入，不是对真实慢磁盘或网络的测速。

`-Pflight_smoke_resume=true` 用于从已经开始返地球的存档副本续跑，不再建造或发射新船。自由转头检查在跨过目标时刻后单次设置朝向，等待 10 个客户端 tick 再比较玩家与相机的真实角度，避免依赖服务端同步恰好落在某一 tick。

截图保存在所选目录的 `screenshots`。完整 GameTest 使用不带该 init 脚本的 `gateTests`；打包使用普通 `build`，不改变发布版本号。
