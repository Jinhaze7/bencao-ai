# 通用图片上传

图片由后端转存到 EasyImages2.0。通用上传接口供业务复用，当前所有已登录且状态正常的账号都可调用。页面中的头像上传入口位于账号菜单的「个人信息」，不再提供独立的「图片上传」菜单和弹窗。

## 配置与启动

图床后台需开启 API 上传，并创建有效的上传 Token。后端配置示例：

```dotenv
EASYIMAGE_UPLOAD_URL=http://127.0.0.1:40061/api/index.php
EASYIMAGE_TOKEN=填写图床的上传Token
EASYIMAGE_TIMEOUT=30s
```

实际 Token 仅放在本地 `.env` 或服务器环境变量中，不放入前端代码、`.env.example` 或版本库。项目的 `.env` 已被 Git 忽略。

Spring Boot 默认不加载 `.env`。从项目根目录启动时，可以显式导入该文件（标准 `KEY=value` 格式，无需 `export`）：

```powershell
mvn.cmd spring-boot:run "-Dspring-boot.run.arguments=--spring.config.import=optional:file:.env[.properties]"
```

也可以在 IDE 的运行配置中设置上述环境变量。修改配置后重启后端。部署时使用已更新的 `frontend/nginx.conf`，其中 `/api/` 请求体上限为 12 MB；Spring 单文件上限为 10 MB，请求上限为 12 MB。图床自身的格式和大小限制也必须允许对应文件。

## 接口

```text
POST /api/uploads/images
Cookie: SESSION=当前登录凭证
X-Requested-With: XMLHttpRequest
Content-Type: multipart/form-data; boundary=由客户端生成
```

表单字段为 `file`，每次上传一张图片。成功返回 HTTP 201：

```json
{
  "url": "http://图床地址/i/图片.png",
  "name": "服务端生成的文件名.png",
  "size": 12345,
  "contentType": "image/png"
}
```

`size` 和 `contentType` 表示上传原文件的大小和识别格式；图床如启用转码或压缩，实际存储结果可能不同。后端按 PNG、JPEG、GIF、WebP 文件签名进行初步检查，不接收 SVG。上游仍负责完整图片解析和存储。原文件名不传给图床，后端使用随机安全文件名。

图床如果返回 `/i/...` 形式的相对地址，后端会基于配置的图床地址补齐为完整 HTTP(S) 链接。

错误格式沿用项目约定：`{"message":"错误说明"}`。未登录为 401，缺少指定请求头为 403，空文件或缺少字段为 400，超限为 413，格式不支持为 415，图床不可达或返回异常为 502，未配置 Token 或图床 API 未开启为 503，上传超时为 504。图床 Token、删除链接及原始错误响应不会返回给浏览器。

## 前端复用

```typescript
import { uploadImage } from './api';

const image = await uploadImage(file, abortController.signal);
// image.url 可用于图片展示，或由具体业务保存到相应记录。
```

`uploadImage` 使用同源 Cookie 和项目写请求头。通用 `request` 方法已支持 `FormData`，浏览器自动生成 multipart boundary，不要手工设置 `Content-Type`。

通用上传本身不新增数据库表，不保存上传历史，也不会自动修改头像或将图片发给模型。业务需要持久化时，将返回的 URL 写入对应业务记录；头像在「个人信息」中保存时写入。

## 用户头像

在「个人信息」中点击「上传头像」或「更换头像」，图片走通用上传接口 `POST /api/uploads/images`，成功后在弹窗内预览，此时只上传文件、不改账号；点击「保存修改」时才通过修改接口写入当前账号，并同时提交名字。未保存直接关闭弹窗不会改动头像。保存后个人信息、账号菜单和聊天消息中的头像同步更新。新用户或旧账号未设置头像时显示默认头像；图片加载失败时显示默认用户图标。

**现有数据库必须先手动执行 `sql/add_user_avatar.sql`，再部署或重启新版本后端。** 此脚本只新增可空的 `user.avatar_url` 字段，可重复执行；不会修改已有账号数据。空库初始化脚本 `sql/init_schema.sql` 已包含该字段，不需要额外迁移。应用启动不会自动执行 SQL。

修改接口为 `PUT /api/auth/me`，请求体为 JSON：`avatarUrl` 可选，省略或为 null 表示不改头像；`username` 必填。头像地址来自通用上传接口的返回，后端只接受合法的绝对 http(s) 链接。成功返回 HTTP 200 和完整当前用户信息（含可空的 `avatarUrl` 字段）。身份仅取自经过校验的当前登录用户，不接受客户端指定其他用户 ID；上传复用通用上传的格式、大小和超时限制，图片格式、大小与超时校验均由通用上传接口负责。头像更新成功后刷新当前登录身份缓存，重新登录时从数据库读取；只改名字不会清除头像。

前端弹窗复用 `uploadImage(file, signal)` 和 `UserAvatar` 展示组件。更换头像不会删除旧图床文件，避免误删仍被其他位置使用的图片。

## 验证

执行 `mvn.cmd -o test` 运行上传服务和控制器测试。服务测试使用本地模拟图床，覆盖 multipart 字段、格式与大小检查、缺少 Token、上游 HTTP/业务错误、API 未开启、无效地址和超时，不访问真实图床。控制器测试单独验证请求和响应格式；登录校验沿用现有 `/api/**` 拦截器。
