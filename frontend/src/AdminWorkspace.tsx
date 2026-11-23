import { useState } from 'react';
import { Alert, Button, Card, Form, Input } from 'antd';
import { request, errorMessage } from './api';
import type { SessionUser } from './types';
import KnowledgeDocuments from './KnowledgeDocuments';

export default function AdminWorkspace({ user }: { user: SessionUser }) {
  const [form] = Form.useForm();
  const [busy, setBusy] = useState(false);
  const [notice, setNotice] = useState<{ text: string; success: boolean } | null>(null);
  async function create(values: { username: string; email: string; password: string }) {
    setBusy(true);
    setNotice(null);
    try {
      const created = await request<SessionUser>('/api/admin/users', { method: 'POST', body: values });
      setNotice({ text: `已创建普通管理员 ${created.username}，登录邮箱为 ${created.email}。`, success: true });
      form.resetFields();
    } catch (error) { setNotice({ text: errorMessage(error), success: false }); }
    finally { setBusy(false); }
  }
  return <div className="admin-workspace">
    <h1>{user.role === 1 ? '超级管理员工作台' : '管理员工作台'}</h1>
    <Alert type="info" showIcon title="知识问答请使用普通用户账号。管理员可在下方管理问答知识库。" />
    <KnowledgeDocuments />
    {user.role === 1 && <Card title="创建普通管理员" style={{ marginTop: 24 }}>
      {notice && <Alert type={notice.success ? 'success' : 'error'} title={notice.text} showIcon style={{ marginBottom: 20 }} />}
      <Form form={form} layout="vertical" disabled={busy} onFinish={create} requiredMark={false}>
        <Form.Item name="username" label="昵称" rules={[{ required: true }, { max: 64 }]}><Input maxLength={64} autoComplete="off" /></Form.Item>
        <Form.Item name="email" label="邮箱" rules={[{ required: true }, { type: 'email' }, { max: 254 }]}><Input type="email" autoComplete="off" /></Form.Item>
        <Form.Item name="password" label="初始密码" rules={[{ required: true }, { min: 8 }, { max: 72 }]}><Input.Password maxLength={72} autoComplete="new-password" /></Form.Item>
        <Button type="primary" htmlType="submit" loading={busy}>创建管理员</Button>
      </Form>
    </Card>}
  </div>;
}
