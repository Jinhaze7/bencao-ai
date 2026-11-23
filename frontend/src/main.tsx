import React from 'react';
import ReactDOM from 'react-dom/client';
import { App as AntApp, ConfigProvider } from 'antd';
import zhCN from 'antd/locale/zh_CN';
import App from './App';
import './styles.css';

ReactDOM.createRoot(document.getElementById('root')!).render(
  <React.StrictMode>
    <ConfigProvider
      locale={zhCN}
      theme={{
        token: {
          colorPrimary: '#174f46',
          colorInfo: '#174f46',
          colorInfoBg: '#e8f0e1',
          colorInfoBorder: '#b7d4b0',
          colorBgLayout: '#faf9f6',
          colorText: '#343833',
          colorTextSecondary: '#7b847d',
          colorBorder: '#e5e8e0',
          borderRadius: 10,
          fontFamily: 'Inter, "Segoe UI", "Microsoft YaHei", sans-serif',
        },
      }}
    >
      <AntApp><App /></AntApp>
    </ConfigProvider>
  </React.StrictMode>,
);
