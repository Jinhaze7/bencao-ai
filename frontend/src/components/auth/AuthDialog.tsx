import { useEffect, useState } from 'react';
import { Alert, Button, Form, Input, Modal, Tabs } from 'antd';
import { LockOutlined, MailOutlined, SafetyCertificateOutlined, UserOutlined } from '@ant-design/icons';
import { errorMessage, request } from '../../api';
import type { SessionUser } from '../../types';

interface Credentials {
  username?: string;
  email: string;
  password: string;
  code?: string;
}

export default function AuthDialog({ open, onClose, onSuccess }: {
  open: boolean;
  onClose: () => void;
  onSuccess: (user: SessionUser) => void;
}) {
  const [form] = Form.useForm<Credentials>();
  const [mode, setMode] = useState('login');
  const [busy, setBusy] = useState(false);
  const [sendingCode, setSendingCode] = useState(false);
  const [countdown, setCountdown] = useState(0);
  const [error, setError] = useState('');

  useEffect(() => {
    if (!countdown) return;
    const timer = window.setTimeout(() => setCountdown(value => value - 1), 1000);
    return () => window.clearTimeout(timer);
  }, [countdown]);

  useEffect(() => { if (open) setError(''); }, [open]);

  async function sendCode() {
    try {
      await form.validateFields(['email']);
      setSendingCode(true);
      setError('');
      await request('/api/auth/email-code', {
        method: 'POST',
        body: { email: form.getFieldValue('email'), purpose: mode === 'register' ? 'register' : 'reset-password' },
      });
      setCountdown(60);
    } catch (reason) {
      if (reason instanceof Error) setError(errorMessage(reason));
    } finally {
      setSendingCode(false);
    }
  }

  async function submit(values: Credentials) {
    setBusy(true);
    setError('');
    try {
      if (mode === 'register') {
        await request('/api/auth/register', { method: 'POST', body: values });
      } else if (mode === 'reset') {
        await request('/api/auth/password/reset', { method: 'POST', body: values });
      }
      const user = await request<SessionUser>('/api/auth/login', {
        method: 'POST', body: { email: values.email, password: values.password },
      });
      form.resetFields();
      onSuccess(user);
    } catch (reason) {
      setError(errorMessage(reason));
    } finally {
      setBusy(false);
    }
  }

  const codeField = <Form.Item label="邮箱验证码">
    <div className="verification-row">
      <Form.Item name="code" noStyle rules={[{ required: true, pattern: /^\d{6}$/, message: '请输入 6 位数字验证码' }]}>
        <Input prefix={<SafetyCertificateOutlined />} placeholder="6 位验证码" inputMode="numeric" maxLength={6} autoComplete="one-time-code" />
      </Form.Item>
      <Button onClick={sendCode} loading={sendingCode} disabled={countdown > 0}>{countdown ? `${countdown}s 后重发` : '发送验证码'}</Button>
    </div>
  </Form.Item>;

  const submitLabel = mode === 'login' ? '登录，继续对话' : mode === 'register' ? '注册并登录' : '重置密码并登录';

  return (
    <Modal open={open} onCancel={busy ? undefined : onClose} footer={null} width={420} centered title={null} maskClosable={!busy}>
      <div className="auth-heading"><img src="/icon.svg" alt="" width={42} height={42} /><h2>登录解锁完整功能</h2></div>
      <Tabs activeKey={mode} onChange={value => { setMode(value); setError(''); form.setFieldValue('code', undefined); }} items={[{ key: 'login', label: '登录' }, { key: 'register', label: '注册账号' }, { key: 'reset', label: '找回密码' }]} />
      {error && <Alert type="error" showIcon title={error} className="auth-error" />}
      <Form form={form} layout="vertical" onFinish={submit} requiredMark={false} disabled={busy}>
        {mode === 'register' && <Form.Item name="username" label="昵称" rules={[{ required: true, message: '请输入昵称' }, { max: 64, message: '昵称最多 64 个字符' }]}><Input prefix={<UserOutlined />} placeholder="怎么称呼你？" autoComplete="nickname" maxLength={64} /></Form.Item>}
        <Form.Item name="email" label="邮箱" rules={[{ required: true, message: '请输入邮箱' }, { type: 'email', message: '请输入有效的邮箱地址' }, { max: 254 }]}><Input prefix={<MailOutlined />} placeholder="输入邮箱地址" autoComplete="email" type="email" /></Form.Item>
        {mode === 'reset' && codeField}
        <Form.Item name="password" label={mode === 'login' ? '密码' : '新密码'} rules={[{ required: true, message: mode === 'login' ? '请输入密码' : '请输入新密码' }, { min: mode === 'login' ? 1 : 8, message: '密码至少需要 8 个字符' }, { max: 72, message: '密码最多 72 个字符' }]}><Input.Password prefix={<LockOutlined />} placeholder={mode === 'login' ? '输入密码' : '至少 8 个字符'} autoComplete={mode === 'login' ? 'current-password' : 'new-password'} maxLength={72} /></Form.Item>
        {mode === 'register' && codeField}
        <Button block type="primary" htmlType="submit" loading={busy} size="large">{submitLabel}</Button>
      </Form>
    </Modal>
  );
}
