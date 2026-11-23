import { Avatar } from 'antd';
import { UserOutlined } from '@ant-design/icons';

export default function UserAvatar({ url, size = 32 }: { url?: string | null; size?: number }) {
  return <Avatar size={size} shape="square" src={url || '/icons/user-avatar.svg'}
    alt="用户头像" icon={<UserOutlined />}
    style={{ flex: 'none', borderRadius: size >= 64 ? 16 : 8 }} />;
}
