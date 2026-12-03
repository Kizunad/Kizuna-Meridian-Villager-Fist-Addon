# 袖手拳（Villager Fist Addon）

村里拳师传下来的拳法：一书三卷，外家沉、内家静、下卷细。本仓提供功法目录、木人桩与拳师职业、打木桩，
以及给 Threatening 的村民入口。文档见 [docs/wiki/Home.md](docs/wiki/Home.md)。

## 构建与测试

不需要维护者用的 kz 脚本。装好 JDK 25，把 [Kizuna-Meridian-Mod-Framework](https://github.com/Kizunad/Kizuna-Meridian-Mod-Framework) 和本仓克隆到同一个目录，在本仓目录运行：

```sh
python3 ../Kizuna-Meridian-Mod-Framework/scripts/siblings.py
./gradlew test
```

`siblings.py` 克隆缺的兄弟仓，并编好编译时要读的别的仓 JAR。GameTest、客户端验收和提 PR 的约定见[参与开发](https://github.com/Kizunad/Kizuna-Meridian-Mod-Framework/blob/main/CONTRIBUTING.md)。
