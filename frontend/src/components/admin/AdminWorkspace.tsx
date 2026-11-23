import { useEffect, useState } from 'react';
import { Alert, App as AntApp, Button, Card, Form, Input, Modal, Table, Tag } from 'antd';
import { request, errorMessage } from '../../api';
import type { AdminUser, SessionUser } from '../../types';
import KnowledgeDocuments from './KnowledgeDocuments';

const ROLE_LABEL: Record<number, string> = { 0: '普通用户', 1: '超级管理员', 2: '普通管理员' };

export default function AdminWorkspace({ user }: { user: SessionUser }) {
  const { message } = AntApp.useApp();
  const [form] = Form.useForm();
  const [busy, setBusy] = useState(false);
  const [notice, setNotice] = useState<{ text: string; success: boolean } | null>(null);
  const [users, setUsers] = useState<AdminUser[]>([]);
  const [loadingUsers, setLoadingUsers] = useState(true);
  const [usersError, setUsersError] = useState('');
  const [resetTarget, setResetTarget] = useState<AdminUser | null>(null);
  const [resetForm] = Form.useForm<{ password: string }>();
  const [resetting, setResetting] = useState(false);
  const [resetError, setResetError] = useState('');

  async function loadUsers() {
    setLoadingUsers(true);
    setUsersError('');
    try { setUsers(await request<AdminUser[]>('/api/admin/users')); }
    catch (error) { setUsersError(errorMessage(error)); }
    finally { setLoadingUsers(false); }
  }

  useEffect(() => { void loadUsers(); }, []);

  async function create(values: { username: string; email: string; password: string }) {
    setBusy(true);
    setNotice(null);
    try {
      const created = await request<SessionUser>('/api/admin/users', { method: 'POST', body: values });
      setNotice({ text: `已创建普通管理员 ${created.username}，登录邮箱为 ${created.email}。`, success: true });
      form.resetFields();
      void loadUsers();
    } catch (error) { setNotice({ text: errorMessage(error), success: false }); }
    finally { setBusy(false); }
  }

  function openReset(target: AdminUser) {
    setResetTarget(target);
    setResetError('');
    resetForm.resetFields();
  }

  async function submitReset(values: { password: string }) {
    if (!resetTarget) return;
    setResetting(true);
    setResetError('');
    try {
      await request<void>(`/api/admin/users/${resetTarget.id}/password`, { method: 'PUT', body: values });
      void message.success(`已重置 ${resetTarget.username} 的登录密码`);
      setResetTarget(null);
    } catch (error) { setResetError(errorMessage(error)); }
    finally { setResetting(false); }
  }

  return <div className="admin-workspace">
    <h1>{user.role === 1 ? '超级管理员工作台' : '管理员工作台'}</h1>
    <Alert className="admin-narrow" type="info" showIcon title="知识问答请使用普通用户账号。管理员可在下方管理问答知识库。" />
    <KnowledgeDocuments />
    <Card title="用户列表" style={{ marginTop: 24 }}>
      {usersError && <Alert type="error" showIcon title={usersError} style={{ marginBottom: 20 }} />}
      <Button disabled={loadingUsers} onClick={() => void loadUsers()} style={{ marginBottom: 16 }}>刷新</Button>
      <Table<AdminUser> className="admin-user-table" rowKey="id" dataSource={users} loading={loadingUsers} pagination={{ pageSize: 10 }}
        scroll={{ x: 820 }}
        locale={{ emptyText: '暂无用户' }}
        columns={[
          { title: '昵称', dataIndex: 'username', width: 160, ellipsis: true },
          { title: '邮箱', dataIndex: 'email', width: 280, ellipsis: true },
          { title: '角色', dataIndex: 'role', width: 120, render: (role: number) =>
            <Tag color={role === 1 ? 'geekblue' : role === 2 ? 'green' : 'default'}>{ROLE_LABEL[role]}</Tag> },
          { title: '状态', dataIndex: 'status', width: 100, render: (status: number) =>
            <Tag color={status === 0 ? 'green' : 'red'}>{status === 0 ? '正常' : '已禁用'}</Tag> },
          { title: '操作', width: 120, render: (_, target) => (user.role === 1 || target.role !== 1)
            ? <Button type="link" onClick={() => openReset(target)}>重置密码</Button>
            : null },
        ]} />
    </Card>
    {user.role === 1 && <Card className="admin-narrow" title="创建普通管理员" style={{ marginTop: 24 }}>
      {notice && <Alert type={notice.success ? 'success' : 'error'} title={notice.text} showIcon style={{ marginBottom: 20 }} />}
      <Form form={form} layout="vertical" disabled={busy} onFinish={create} requiredMark={false}>
        <Form.Item name="username" label="昵称" rules={[{ required: true }, { max: 64 }]}><Input maxLength={64} autoComplete="off" /></Form.Item>
        <Form.Item name="email" label="邮箱" rules={[{ required: true }, { type: 'email' }, { max: 254 }]}><Input type="email" autoComplete="off" /></Form.Item>
        <Form.Item name="password" label="初始密码" rules={[{ required: true }, { min: 8 }, { max: 72 }]}><Input.Password maxLength={72} autoComplete="new-password" /></Form.Item>
        <Button type="primary" htmlType="submit" loading={busy}>创建管理员</Button>
      </Form>
    </Card>}
    <Modal title={`重置密码：${resetTarget?.username ?? ''}`} open={resetTarget !== null} centered
      onCancel={resetting ? undefined : () => setResetTarget(null)} maskClosable={!resetting}
      okText="确认重置" cancelText="取消" confirmLoading={resetting} onOk={() => resetForm.submit()}>
      {resetError && <Alert type="error" showIcon title={resetError} style={{ marginBottom: 20 }} />}
      <Form form={resetForm} layout="vertical" onFinish={submitReset} requiredMark={false} disabled={resetting}>
        <Form.Item name="password" label="新密码" rules={[{ required: true }, { min: 8 }, { max: 72 }]}>
          <Input.Password maxLength={72} autoComplete="new-password" placeholder="至少 8 个字符" />
        </Form.Item>
      </Form>
    </Modal>
  </div>;
}
