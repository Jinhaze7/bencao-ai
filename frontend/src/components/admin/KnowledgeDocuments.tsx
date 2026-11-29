import { useEffect, useState } from 'react';
import { Alert, Button, Card, Drawer, Popconfirm, Space, Table, Upload } from 'antd';
import { errorMessage, request } from '../../api';

type KnowledgeDocument = { id: string; name: string; chunks: number };
type KnowledgeChunk = { number: number; text: string };

export default function KnowledgeDocuments() {
  const [documents, setDocuments] = useState<KnowledgeDocument[]>([]);
  const [busy, setBusy] = useState(false);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  const [chunksDoc, setChunksDoc] = useState<KnowledgeDocument | null>(null);
  const [chunks, setChunks] = useState<KnowledgeChunk[]>([]);
  const [chunksLoading, setChunksLoading] = useState(false);
  const [chunksError, setChunksError] = useState('');

  async function refresh() {
    setLoading(true);
    try { setDocuments(await request<KnowledgeDocument[]>('/api/admin/knowledge/documents')); }
    catch (cause) { setError(errorMessage(cause)); }
    finally { setLoading(false); }
  }
  useEffect(() => { void refresh(); }, []);

  async function upload(file: File) {
    setBusy(true); setError('');
    try {
      const body = new FormData(); body.append('file', file);
      await request<KnowledgeDocument>('/api/admin/knowledge/documents', { method: 'POST', body });
      await refresh();
    } catch (cause) { setError(errorMessage(cause)); }
    finally { setBusy(false); }
  }

  async function remove(id: string) {
    setBusy(true); setError('');
    try {
      await request<void>(`/api/admin/knowledge/documents/${id}`, { method: 'DELETE' });
      await refresh();
    } catch (cause) { setError(errorMessage(cause)); }
    finally { setBusy(false); }
  }

  async function openChunks(doc: KnowledgeDocument) {
    setChunksDoc(doc);
    setChunks([]);
    setChunksError('');
    setChunksLoading(true);
    try {
      setChunks(await request<KnowledgeChunk[]>(`/api/admin/knowledge/documents/${doc.id}/chunks`));
    } catch (cause) { setChunksError(errorMessage(cause)); }
    finally { setChunksLoading(false); }
  }

  function closeChunks() {
    setChunksDoc(null);
    setChunks([]);
    setChunksError('');
  }

  return <Card title="知识库文档" style={{ marginTop: 24 }}>
    <Space orientation="vertical" style={{ width: '100%' }} size="middle">
      <Alert type="info" showIcon title="上传 UTF-8 编码的 TXT 或 Markdown 文档（最多 10 MB）。系统自动分块并建立向量索引，供所有普通用户问答时检索。" />
      {error && <Alert type="error" showIcon title={error} />}
      <Space>
        <Upload accept=".txt,.md" showUploadList={false} disabled={busy}
          beforeUpload={file => { void upload(file); return false; }}>
          <Button type="primary" loading={busy}>上传知识文档</Button>
        </Upload>
        <Button disabled={busy} onClick={() => { setError(''); void refresh(); }}>刷新</Button>
      </Space>
      <Table<KnowledgeDocument> rowKey="id" dataSource={documents} loading={loading} pagination={{ pageSize: 10 }}
        locale={{ emptyText: '暂无知识文档，请上传文档建立知识库' }}
        columns={[
          { title: '文档名称', dataIndex: 'name' },
          { title: '分块数量', dataIndex: 'chunks', width: 100 },
          { title: '操作', width: 160, render: (_, doc) => <Space size="small">
            <Button type="link" disabled={busy} onClick={() => openChunks(doc)}>分片详情</Button>
            <Popconfirm title="确定删除该知识文档？" onConfirm={() => remove(doc.id)}>
              <Button danger type="link" disabled={busy}>删除</Button>
            </Popconfirm>
          </Space> },
        ]} />
    </Space>
    <Drawer title={chunksDoc ? `分片详情：${chunksDoc.name}（共 ${chunksDoc.chunks} 片）` : '分片详情'}
      open={chunksDoc !== null} onClose={closeChunks} width={720} destroyOnHidden>
      {chunksError && <Alert type="error" showIcon title={chunksError} style={{ marginBottom: 16 }} />}
      <Table<KnowledgeChunk> rowKey="number" dataSource={chunks} loading={chunksLoading}
        pagination={{ pageSize: 5, showSizeChanger: false }} locale={{ emptyText: '暂无分片内容' }}
        columns={[
          { title: '分片编号', dataIndex: 'number', width: 100 },
          { title: '内容', dataIndex: 'text', render: text => <div style={{ whiteSpace: 'pre-wrap', wordBreak: 'break-word', lineHeight: 1.7 }}>{text}</div> },
        ]} />
    </Drawer>
  </Card>;
}
