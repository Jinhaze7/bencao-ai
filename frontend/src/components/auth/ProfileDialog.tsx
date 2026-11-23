import { useEffect, useRef, useState } from 'react';
import { Alert, Button, Form, Input, Modal, Typography, Upload } from 'antd';
import { MailOutlined, UploadOutlined, UserOutlined } from '@ant-design/icons';
import { ApiError, errorMessage, request, uploadImage } from '../../api';
import type { SessionUser } from '../../types';
import UserAvatar from '../common/UserAvatar';

export default function ProfileDialog({ open, user, onClose, onSuccess, onSessionExpired }: {
  open: boolean;
  user: SessionUser;
  onClose: () => void;
  onSuccess: (user: SessionUser) => void;
  onSessionExpired: (reason: unknown) => void;
}) {
  const [form] = Form.useForm<{ username: string }>();
  const username = Form.useWatch('username', form);
  const [avatarUrl, setAvatarUrl] = useState<string | null>(null);
  const [saving, setSaving] = useState(false);
  const [uploading, setUploading] = useState(false);
  const [error, setError] = useState('');
  const saveLock = useRef(false);
  const uploadController = useRef<AbortController | null>(null);
  const busy = saving || uploading;

  useEffect(() => () => uploadController.current?.abort(), []);

  useEffect(() => {
    if (open) {
      form.setFieldsValue({ username: user.username });
      setAvatarUrl(user.avatarUrl);
      setError('');
    }
  }, [open, user.id, user.username, user.avatarUrl, form]);

  async function save(values: { username: string }) {
    if (saveLock.current || uploadController.current) return;
    saveLock.current = true;
    setSaving(true);
    setError('');
    try {
      const updated = await request<SessionUser>('/api/auth/me', {
        method: 'PUT', body: { username: values.username.trim(), avatarUrl },
      });
      onSuccess(updated);
    } catch (reason) {
      if (reason instanceof ApiError && reason.status === 401) onSessionExpired(reason);
      else setError(errorMessage(reason));
    } finally {
      saveLock.current = false;
      setSaving(false);
    }
  }

  async function pickAvatar(file: File) {
    if (saveLock.current || uploadController.current) return;
    const controller = new AbortController();
    uploadController.current = controller;
    setUploading(true);
    setError('');
    try {
      const image = await uploadImage(file, controller.signal);
      if (!controller.signal.aborted) setAvatarUrl(image.url);
    } catch (reason) {
      if (controller.signal.aborted) return;
      if (reason instanceof ApiError && reason.status === 401) onSessionExpired(reason);
      else setError(errorMessage(reason));
    } finally {
      if (uploadController.current === controller) uploadController.current = null;
      if (!controller.signal.aborted) setUploading(false);
    }
  }

  const changed = username?.trim() !== user.username || avatarUrl !== user.avatarUrl;

  return <Modal open={open} title="个人信息" width={420} centered
    onCancel={busy ? undefined : onClose} closable={!busy} maskClosable={!busy}
    onOk={() => form.submit()} okText="保存修改" cancelText="取消" confirmLoading={saving}
    cancelButtonProps={{ disabled: busy }}
    okButtonProps={{ disabled: uploading || !username?.trim() || !changed }}>
    <div className="profile-avatar">
      <UserAvatar url={avatarUrl} size={72} />
      <Upload accept="image/png,image/jpeg,image/gif,image/webp,.png,.jpg,.jpeg,.gif,.webp"
        showUploadList={false} multiple={false} maxCount={1} disabled={busy}
        beforeUpload={file => { void pickAvatar(file); return false; }}>
        <Button icon={<UploadOutlined />} loading={uploading} disabled={saving}>
          {uploading ? '正在上传…' : avatarUrl ? '更换头像' : '上传头像'}
        </Button>
      </Upload>
      <Typography.Text type="secondary" style={{ fontSize: 12, textAlign: 'center' }}>
        PNG、JPEG、GIF、WebP，最大 10 MB，保存修改后生效
      </Typography.Text>
    </div>
    {error && <Alert type="error" showIcon title={error} className="auth-error" />}
    <Form form={form} layout="vertical" onFinish={save} requiredMark={false} disabled={busy}>
      <Form.Item name="username" label="名字" rules={[
        { required: true, whitespace: true, message: '请输入名字' },
        { max: 64, message: '名字最多 64 个字符' },
      ]}><Input prefix={<UserOutlined />} autoComplete="nickname" maxLength={64} /></Form.Item>
      <Form.Item label="邮箱"><Input rootClassName="profile-email" prefix={<MailOutlined />} value={user.email} disabled autoComplete="email" /></Form.Item>
    </Form>
  </Modal>;
}
