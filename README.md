# 本地双域名邮箱系统

一个基于 Spring Boot + Thymeleaf + MySQL + OpenSearch 的本地邮箱演示项目。

项目目标是用一套代码同时启动两个隔离的邮箱服务实例，分别模拟两个域名：

- `mail1.local`
- `mail2.local`

两个实例可以互相发邮件，但各自的数据库 schema、附件目录、索引前缀和运行配置彼此隔离。

---

## 1. 项目内容

当前项目实现了一个本地邮件系统最小可用闭环，并在此基础上加入了演示型增强能力。

### 已实现功能

- 用户注册、登录、退出
- 收件箱、发件箱、草稿箱
- 写邮件、保存草稿、查看邮件详情
- 快捷回复
- 联系人群组与群组群发
- 本域投递与双域跨实例投递
- 邮件撤回
- 图片附件上传
- 附件内容校验、类型限制、尺寸限制、路径隔离
- 附件加密落盘
- 按“同一用户”范围进行正文和附件去重
- OpenSearch 多字段搜索与模糊检索

### 当前约束

- 只模拟两个固定域名，不接入真实 SMTP
- 第一版附件只开放图片类型
- 不支持抄送、密送、富文本、分页、OCR
- 搜索只索引邮件文本信息和附件文件名，不索引图片内容

---

## 2. 总体架构

### 双实例运行模型

同一个 Spring Boot 工程通过两套配置运行两份服务：

| 实例 | 域名 | 端口 | 数据库 | 存储目录 | 搜索索引前缀 |
|---|---|---:|---|---|---|
| 默认实例 | `mail1.local` | `8081` | `mail_domain1` | `./data/mail1` | `mail1_messages` |
| `domain2` | `mail2.local` | `8082` | `mail_domain2` | `./data/mail2` | `mail2_messages` |

### 中间件

- MySQL 8：存储用户、邮件、群组、附件元数据
- OpenSearch 2：邮件搜索和模糊检索

### 跨域投递方式

- 当前实例识别收件人域名
- 本域邮件直接写入本地收件箱
- 对端域邮件通过内部 HTTP 接口投递：
  - `POST /internal/relay/messages`
  - `POST /internal/relay/messages/{logicalMessageId}/recall`

---

## 3. 技术栈

- Java 17
- Maven
- Spring Boot 3.3.x
- Spring Web
- Spring Security
- Spring Data JPA
- Thymeleaf
- MySQL 8
- OpenSearch 2

---

## 4. 项目结构

### 根目录结构

```text
.
├── docker-compose.yml
├── docker/
│   └── mysql/
│       └── init/
│           └── 01-init.sql
├── pom.xml
├── src/
│   ├── main/
│   │   ├── java/com/example/mail/
│   │   └── resources/
│   └── test/
└── README.md
```

### Java 包结构

```text
src/main/java/com/example/mail
├── MailApplication.java
├── config/
│   ├── MailProperties.java
│   ├── SearchEngineProperties.java
│   ├── SecurityConfig.java
│   └── UiProperties.java
├── controller/
│   ├── AuthController.java
│   ├── GlobalModelAdvice.java
│   ├── GroupController.java
│   ├── InternalRelayController.java
│   ├── MailController.java
│   └── SearchController.java
├── dto/
│   ├── ComposeForm.java
│   ├── GroupForm.java
│   ├── RegisterForm.java
│   ├── RelayAttachmentDto.java
│   ├── RelayMailRequest.java
│   ├── RelayMailResponse.java
│   └── SearchQuery.java
├── entity/
│   ├── AttachmentBlob.java
│   ├── ContactGroup.java
│   ├── ContactGroupMember.java
│   ├── DeliveryStatus.java
│   ├── MailContent.java
│   ├── MailboxType.java
│   ├── Message.java
│   ├── MessageAttachment.java
│   ├── MessageRecipient.java
│   ├── RecallStatus.java
│   ├── RecipientType.java
│   └── UserAccount.java
├── repository/
│   ├── AttachmentBlobRepository.java
│   ├── ContactGroupRepository.java
│   ├── MailContentRepository.java
│   ├── MessageAttachmentRepository.java
│   ├── MessageRepository.java
│   └── UserAccountRepository.java
├── search/
│   └── SearchService.java
└── service/
    ├── AttachmentStorageService.java
    ├── CurrentUserService.java
    ├── GroupService.java
    ├── MailService.java
    ├── MailValidationException.java
    ├── RelayClientService.java
    └── UserService.java
```

### 资源目录结构

```text
src/main/resources
├── application.yml
├── application-domain2.yml
├── static/css/
│   └── app.css
└── templates/
    ├── compose.html
    ├── groups.html
    ├── login.html
    ├── mailbox.html
    ├── message.html
    ├── register.html
    ├── search.html
    └── fragments/layout.html
```

### 包职责说明

- `config`
  - 配置属性绑定、安全配置、页面公共配置
- `controller`
  - 页面控制器与内部中继接口
- `dto`
  - 页面表单对象和跨实例中继对象
- `entity`
  - JPA 实体与业务枚举
- `repository`
  - 数据访问层
- `service`
  - 用户、邮件、群组、附件、跨域投递等核心业务逻辑
- `search`
  - OpenSearch 索引同步与搜索查询

---

## 5. 数据与安全设计

### 数据隔离

- `mail1.local` 使用 `mail_domain1`
- `mail2.local` 使用 `mail_domain2`
- 两个实例附件分别写入：
  - `./data/mail1`
  - `./data/mail2`
- 两个实例搜索索引前缀不同，不共享搜索数据

### 去重规则

- 正文去重：同一用户、相同正文内容哈希复用 `message_contents`
- 附件去重：同一用户、相同附件内容哈希复用 `attachment_blobs`
- 不跨用户去重
- 不跨实例去重

### 文件安全

- 白名单限制图片 MIME 类型
- 校验扩展名与内容类型一致
- 使用服务端嗅探识别实际图片类型
- 检查图片尺寸上限
- 限制单文件和总文件大小
- 使用随机文件名落盘
- 禁止使用用户原始文件名作为真实存储路径
- 下载时要求登录并校验归属
- 使用实例级密钥对附件进行 AES/GCM 加密落盘

---

## 6. 主要页面与接口

### 页面路由

- `GET /register`
- `GET /login`
- `GET /inbox`
- `GET /sent`
- `GET /drafts`
- `GET /compose`
- `GET /groups`
- `GET /search`
- `GET /mail/{id}`
- `GET /attachments/{id}`

### 表单接口

- `POST /register`
- `POST /drafts/save`
- `POST /mail/send`
- `POST /mail/{id}/reply`
- `POST /mail/{id}/recall`
- `POST /groups`

### 内部中继接口

- `POST /internal/relay/messages`
- `POST /internal/relay/messages/{logicalMessageId}/recall`

---

## 7. 环境要求

本地建议具备以下环境：

- JDK 17
- Maven 3.9+
- Docker
- Docker Compose

可通过以下命令确认：

```bash
java -version
mvn -version
docker --version
docker compose version
```

---

## 8. 启动前准备

### 8.1 配置 hosts

在本机 `hosts` 文件中加入：

```text
127.0.0.1 mail1.local
127.0.0.1 mail2.local
```

macOS / Linux 常见位置：

```bash
/etc/hosts
```

### 8.2 启动中间件

在项目根目录运行：

```bash
docker compose up -d
```

查看容器状态：

```bash
docker compose ps
```

停止中间件：

```bash
docker compose down
```

如果需要连同 volume 一起清理：

```bash
docker compose down -v
```

### 8.3 初始化与构建

首次构建：

```bash
mvn test -Dmaven.repo.local=.m2
```

说明：

- `-Dmaven.repo.local=.m2` 会把 Maven 仓库放到项目目录内
- 这样在受限环境下更稳定，也避免污染全局 `~/.m2`

---

## 9. 启动命令

### 9.1 启动默认实例 `mail1.local`

```bash
mvn spring-boot:run -Dmaven.repo.local=.m2
```

默认实例信息：

- 域名：`mail1.local`
- 端口：`8081`
- 数据库：`mail_domain1`
- 存储目录：`./data/mail1`

### 9.2 启动第二实例 `mail2.local`

新开一个终端，在同一项目目录运行：

```bash
mvn spring-boot:run -Dmaven.repo.local=.m2 -Dspring-boot.run.profiles=domain2
```

第二实例信息：

- 域名：`mail2.local`
- 端口：`8082`
- 数据库：`mail_domain2`
- 存储目录：`./data/mail2`

### 9.3 打包运行

如果你更希望先打包再运行：

```bash
mvn clean package -Dmaven.repo.local=.m2
```

启动默认实例：

```bash
java -jar target/dual-domain-mail-0.0.1-SNAPSHOT.jar
```

启动第二实例：

```bash
java -jar target/dual-domain-mail-0.0.1-SNAPSHOT.jar --spring.profiles.active=domain2
```

---

## 10. 访问地址

推荐访问：

- [http://mail1.local:8081](http://mail1.local:8081)
- [http://mail2.local:8082](http://mail2.local:8082)

也可以访问：

- [http://localhost:8081](http://localhost:8081)
- [http://localhost:8082](http://localhost:8082)

---

## 11. 典型使用流程

### 体验本域发信

1. 打开 `mail1.local:8081`
2. 注册 `alice`
3. 再注册一个同域用户，比如 `bob`
4. 用 `alice@mail1.local` 登录
5. 给 `bob@mail1.local` 发一封邮件
6. 切换到 `bob@mail1.local` 登录查看收件箱

### 体验跨域发信

1. 在 `mail1.local:8081` 注册 `alice`
2. 在 `mail2.local:8082` 注册 `carol`
3. 用 `alice@mail1.local` 登录
4. 向 `carol@mail2.local` 发邮件
5. 在第二个实例登录 `carol@mail2.local` 查看收件

### 体验撤回

1. 发出一封邮件
2. 进入发件箱打开邮件详情
3. 在 2 分钟内点击“撤回邮件”
4. 收件侧收件箱会同步变更状态

### 体验搜索

1. 先准备若干邮件数据
2. 打开 `/search`
3. 输入主题关键字、正文片段、收件人或附件名
4. 系统会按当前箱体做模糊检索

---

## 12. 关键配置说明

配置文件：

- [application.yml](/Users/dcy/Documents/self/vibe_coding/260326_v1/src/main/resources/application.yml)
- [application-domain2.yml](/Users/dcy/Documents/self/vibe_coding/260326_v1/src/main/resources/application-domain2.yml)

### 邮件配置

- `mail.domain`
  - 当前实例所属域名
- `mail.peer-domain`
  - 对端实例域名
- `mail.peer-base-url`
  - 对端服务地址
- `mail.relay-token`
  - 内部中继认证 token
- `mail.storage-dir`
  - 当前实例附件存储目录
- `mail.recall-window-minutes`
  - 邮件撤回时间窗口

### 附件配置

- `mail.attachment.max-size-bytes`
- `mail.attachment.max-total-size-bytes`
- `mail.attachment.max-width`
- `mail.attachment.max-height`
- `mail.attachment.allowed-types`

### 存储加密配置

- `mail.storage.master-key`
  - 当前实例附件加密主密钥

### 搜索配置

- `search.engine.base-url`
  - OpenSearch 地址
- `search.engine.index-prefix`
  - 当前实例索引前缀

---

## 13. 数据库与搜索初始化

### MySQL 初始化

MySQL 初始化脚本在：

- [01-init.sql](/Users/dcy/Documents/self/vibe_coding/260326_v1/docker/mysql/init/01-init.sql)

启动容器时会自动创建：

- `mail_domain1`
- `mail_domain2`

### OpenSearch 索引

应用启动时会自动尝试创建索引。

默认索引名：

- `mail1_messages`
- `mail2_messages`

---

## 14. 常用命令清单

### 构建与测试

```bash
mvn test -Dmaven.repo.local=.m2
```

### 清理并重新打包

```bash
mvn clean package -Dmaven.repo.local=.m2
```

### 启动默认实例

```bash
mvn spring-boot:run -Dmaven.repo.local=.m2
```

### 启动第二实例

```bash
mvn spring-boot:run -Dmaven.repo.local=.m2 -Dspring-boot.run.profiles=domain2
```

### 启动中间件

```bash
docker compose up -d
```

### 查看中间件状态

```bash
docker compose ps
```

### 停止中间件

```bash
docker compose down
```

### 清理容器和数据卷

```bash
docker compose down -v
```

---

## 15. 建议的启动顺序

建议严格按下面顺序启动：

1. 配置 `hosts`
2. 运行 `docker compose up -d`
3. 执行 `mvn test -Dmaven.repo.local=.m2`
4. 启动默认实例
5. 启动 `domain2` 实例
6. 在两个实例分别注册用户并联调

---

## 16. 常见问题

### 1. 为什么要用 `-Dmaven.repo.local=.m2`？

为了把 Maven 依赖缓存写到项目目录，避免某些环境下无法写入全局 `~/.m2`。

### 2. 为什么访问 `mail1.local` 失败？

通常是 `hosts` 没配好，或者系统 DNS 缓存还没刷新。

### 3. 为什么跨域发送失败？

优先检查：

- 两个 Spring Boot 实例是否都启动了
- `mail.peer-base-url` 是否正确
- 两边 `mail.relay-token` 是否一致
- 对端用户是否已注册

### 4. 为什么搜不到邮件？

优先检查：

- OpenSearch 容器是否正常运行
- 应用是否已经在保存/发送邮件后完成索引写入
- 搜索的是当前登录用户可见的箱体

### 5. 为什么附件上传失败？

可能原因：

- 文件不是 JPG/PNG/GIF
- 文件尺寸超限
- 图片内容与扩展名不匹配
- 图片像素尺寸超限

---

## 17. 后续可扩展方向

- 抄送 / 密送
- 富文本邮件
- 附件预览
- 分页与排序
- 真实 SMTP/IMAP 模拟
- OCR 与附件全文检索
- 管理后台
- 异步消息队列投递

---

## 18. 相关文件

关键入口文件：

- [pom.xml](/Users/dcy/Documents/self/vibe_coding/260326_v1/pom.xml)
- [docker-compose.yml](/Users/dcy/Documents/self/vibe_coding/260326_v1/docker-compose.yml)
- [MailApplication.java](/Users/dcy/Documents/self/vibe_coding/260326_v1/src/main/java/com/example/mail/MailApplication.java)
- [MailService.java](/Users/dcy/Documents/self/vibe_coding/260326_v1/src/main/java/com/example/mail/service/MailService.java)
- [AttachmentStorageService.java](/Users/dcy/Documents/self/vibe_coding/260326_v1/src/main/java/com/example/mail/service/AttachmentStorageService.java)
- [SearchService.java](/Users/dcy/Documents/self/vibe_coding/260326_v1/src/main/java/com/example/mail/search/SearchService.java)

---

## 19. 当前状态

当前工程已经可以成功执行：

```bash
mvn test -Dmaven.repo.local=.m2
```

如果你愿意，我下一步可以继续帮你补两类内容：

1. 给 README 加上“接口时序图 / 架构图”
2. 再补一份“开发者手册”和“演示脚本”
