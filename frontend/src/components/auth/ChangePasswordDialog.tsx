import { useEffect, useState } from 'react';
import { Alert, Button, Form, Input, Modal, Typography } from 'antd';
import { LockOutlined, SafetyCertificateOutlined } from '@ant-design/icons';
import { ApiError, errorMessage, request } from '../../api';
import type { SessionUser } from '../../types';

interface ChangePasswordForm {
  code: string;
  password: string;
  confirm: string;
}

export default function ChangePasswordDialog({ open, user, onClose, onPasswordChanged, onSessionExpired }: {
  open: boolean;
  user: SessionUser;
  onClose: () => void;
  onPasswordChanged: () => void;
  onSessionExpired: (reason: unknown) => void;
}) {
  const [form] = Form.useForm<ChangePasswordForm>();
  const [busy, setBusy] = useState(false);
  const [sendingCode, setSendingCode] = useState(false);
  const [countdown, setCountdown] = useState(0);
  const [error, setError] = useState('');

  useEffect(() => {
    if (!countdown) return;
    const timer = window.setTimeout(() => setCountdown(value => value - 1), 1000);
    return () => window.clearTimeout(timer);
  }, [countdown]);

  useEffect(() => {
    if (open) {
      form.resetFields();
      setError('');
      setCountdown(0);
    }
  }, [open, form]);

  async function sendCode() {
    try {
      setSendingCode(true);
      setError('');
      await request('/api/auth/password/email-code', { method: 'POST' });
      setCountdown(60);
    } catch (reason) {
      if (reason instanceof ApiError && reason.status === 401) onSessionExpired(reason);
      else setError(errorMessage(reason));
    } finally {
      setSendingCode(false);
    }
  }

  async function submit(values: ChangePasswordForm) {
    setBusy(true);
    setError('');
    try {
      await request('/api/auth/password', { method: 'PUT', body: { code: values.code, password: values.password } });
      onPasswordChanged();
    } catch (reason) {
      if (reason instanceof ApiError && reason.status === 401) onSessionExpired(reason);
      else setError(errorMessage(reason));
    } finally {
      setBusy(false);
    }
  }

  return <Modal open={open} title="修改密码" width={420} centered
    onCancel={busy ? undefined : onClose} closable={!busy} maskClosable={!busy}
    onOk={() => form.submit()} okText="确认修改" cancelText="取消" confirmLoading={busy}
    cancelButtonProps={{ disabled: busy }} okButtonProps={{ disabled: sendingCode }}>
    <Typography.Paragraph type="secondary" style={{ marginBottom: 16 }}>
      验证码将发送至 <strong>{user.email}</strong>，用于确认本人操作。
    </Typography.Paragraph>
    {error && <Alert type="error" showIcon title={error} className="auth-error" />}
    <Form form={form} layout="vertical" onFinish={submit} requiredMark={false} disabled={busy}>
      <Form.Item label="邮箱验证码">
        <div className="verification-row">
          <Form.Item name="code" noStyle rules={[{ required: true, pattern: /^\d{6}$/, message: '请输入 6 位数字验证码' }]}>
            <Input prefix={<SafetyCertificateOutlined />} placeholder="6 位验证码" inputMode="numeric" maxLength={6} autoComplete="one-time-code" />
          </Form.Item>
          <Button onClick={sendCode} loading={sendingCode} disabled={countdown > 0}>{countdown ? `${countdown}s 后重发` : '发送验证码'}</Button>
        </div>
      </Form.Item>
      <Form.Item name="password" label="新密码" rules={[{ required: true, message: '请输入新密码' }, { min: 8, message: '密码至少需要 8 个字符' }, { max: 72, message: '密码最多 72 个字符' }]}>
        <Input.Password prefix={<LockOutlined />} placeholder="至少 8 个字符" autoComplete="new-password" maxLength={72} />
      </Form.Item>
      <Form.Item name="confirm" label="确认新密码" dependencies={['password']} rules={[
        { required: true, message: '请再次输入新密码' },
        ({ getFieldValue }) => ({
          validator(_, value) {
            if (!value || getFieldValue('password') === value) return Promise.resolve();
            return Promise.reject(new Error('两次输入的密码不一致'));
          },
        }),
      ]}>
        <Input.Password prefix={<LockOutlined />} placeholder="再次输入新密码" autoComplete="new-password" maxLength={72} />
      </Form.Item>
    </Form>
  </Modal>;
}
