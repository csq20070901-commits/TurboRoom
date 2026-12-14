# 参与贡献

本项目使用 [MIT 许可证](LICENSE)：任何人都可以自由复制、修改、再发布，改进之后也欢迎合并回主仓库。

## 三种参与方式

### 1. 复制一份自己改（最简单）

1. 打开 https://github.com/csq20070901-commits/TurboRoom
2. 点击右上角 **Use this template** → **Create a new repository**
3. 填一个仓库名并创建，这份代码就完全属于你的账号，可以随意提交、随意改造

### 2. Fork + Pull Request（改完还能合并回主仓库）

```bash
# 1) 在 GitHub 页面点击 Fork，然后克隆自己的副本
git clone https://github.com/<你的用户名>/TurboRoom.git
cd TurboRoom

# 2) 新建分支
git checkout -b fix/你的改动说明

# 3) 改代码、本地跑通、提交
git add .
git commit -m "fix: 说明改了什么"
git push origin fix/你的改动说明
```

推送后回到 GitHub 页面，点击 **Compare & pull request**，填写改动说明后提交即可。

### 3. 成为协作者（可直接推送到 main）

把 GitHub 用户名发给仓库所有者，在 *Settings → Collaborators* 中添加，接受邀请后就能直接 clone 主仓库并推送。

## 本地运行

需要 JDK 11、MySQL 8、Node.js 20 或更高版本。

**后端**（`后端/studyroom-reservation`）

1. 在 IDEA 中导入 `后端/studyroom-reservation/pom.xml`，SDK 选 JDK 11
2. 把 `数据库脚本/meetroom.sql` 导入 MySQL 8（默认库名 `dev`）
3. 按本机情况修改 `后端/studyroom-reservation/meetroom-server/src/main/resources/application-dev.yml` 中的数据库账号密码
4. 执行 `mvn clean package`，然后运行 `meetroom-server/target/meetroom-server-0.0.1-SNAPSHOT.jar`，默认端口 8888

**前端**（二选一）

- `前端/meetroom-vue`：Vue 3 + Vite，`npm install` 之后 `npm run dev`
- `前端/meetroom-web`：纯静态页面 + Node 代理，`npm start`（无需安装依赖），访问 http://localhost:3000

## 提交信息约定（可选）

- `feat:` 新功能
- `fix:` 修复问题
- `docs:` 文档
- `refactor:` 重构
- `test:` 测试

## 已知限制

- 原后端 `MeetService.meetJoin` 尚未把预约写入数据库
- 部分管理端写入、导出、核销接口返回“功能暂不开放”
- 页面展示的是接口真实返回结果，登录与预约功能需要真实数据库联调