import React from 'react';
import ReactDOM from 'react-dom/client';
import { App as AntApp, ConfigProvider, theme as antdTheme } from 'antd';
import zhCN from 'antd/locale/zh_CN';
import App from './App';
import { ThemeProvider, useTheme } from './theme';
import './styles.css';

const sharedToken = {
  borderRadius: 10,
  fontFamily: 'Inter, "Segoe UI", "Microsoft YaHei", sans-serif',
};

const lightToken = {
  colorPrimary: '#174f46',
  colorInfo: '#174f46',
  colorInfoBg: '#e8f0e1',
  colorInfoBorder: '#b7d4b0',
  colorBgLayout: '#faf9f6',
  colorText: '#343833',
  colorTextSecondary: '#7b847d',
  colorBorder: '#e5e8e0',
};

const darkToken = {
  colorPrimary: '#7fb699',
  colorInfo: '#7fb699',
  colorInfoBg: '#243429',
  colorInfoBorder: '#3c5745',
  colorBgLayout: '#141815',
  colorText: '#e3eae1',
  colorTextSecondary: '#95a298',
  colorBorder: '#323b34',
};

function ThemedApp() {
  const { resolvedTheme } = useTheme();
  const isDark = resolvedTheme === 'dark';
  return (
    <ConfigProvider
      locale={zhCN}
      theme={{
        algorithm: isDark ? antdTheme.darkAlgorithm : antdTheme.defaultAlgorithm,
        token: { ...sharedToken, ...(isDark ? darkToken : lightToken) },
      }}
    >
      <AntApp><App /></AntApp>
    </ConfigProvider>
  );
}

ReactDOM.createRoot(document.getElementById('root')!).render(
  <React.StrictMode>
    <ThemeProvider><ThemedApp /></ThemeProvider>
  </React.StrictMode>,
);
