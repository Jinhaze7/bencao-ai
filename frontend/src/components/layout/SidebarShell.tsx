import { useEffect, useRef, useState } from 'react';
import type { CSSProperties, ReactNode } from 'react';
import { Drawer } from 'antd';
import { SIDEBAR_DEFAULT_WIDTH, SIDEBAR_MIN_WIDTH, clampSidebarWidth, sidebarMaxWidth } from '../../utils';

export default function SidebarShell({ collapsed, width, drawerOpen, onWidthChange, onDrawerClose, children }: {
  collapsed: boolean;
  width: number;
  drawerOpen: boolean;
  onWidthChange: (width: number) => void;
  onDrawerClose: () => void;
  children: ReactNode;
}) {
  const [resizing, setResizing] = useState(false);
  const drag = useRef<{ pointerId: number; startX: number; startWidth: number } | null>(null);

  useEffect(() => {
    const reset = () => { drag.current = null; setResizing(false); };
    window.addEventListener('resize', reset);
    return () => window.removeEventListener('resize', reset);
  }, []);

  useEffect(() => {
    if (!resizing) return;
    document.body.classList.add('resizing-sidebar');
    return () => document.body.classList.remove('resizing-sidebar');
  }, [resizing]);

  function finishResize() {
    drag.current = null;
    setResizing(false);
  }

  return <>
    <aside id="conversation-sidebar" className={`sidebar${collapsed ? ' is-collapsed' : ''}${resizing ? ' is-resizing' : ''}`} inert={collapsed} aria-hidden={collapsed} style={{ width: collapsed ? 0 : width, '--sidebar-width': `${width}px` } as CSSProperties}>
      {children}
      <div
        className={`sidebar-resizer${resizing ? ' is-resizing' : ''}`}
        role="separator"
        aria-label="调整对话列表宽度"
        aria-controls="conversation-sidebar"
        aria-orientation="vertical"
        aria-valuemin={SIDEBAR_MIN_WIDTH}
        aria-valuemax={sidebarMaxWidth()}
        aria-valuenow={Math.round(width)}
        aria-valuetext={`${Math.round(width)} 像素`}
        tabIndex={0}
        title="拖动调整宽度，双击恢复默认宽度"
        onPointerDown={event => {
          if (event.button !== 0 || !event.isPrimary) return;
          event.preventDefault();
          event.currentTarget.setPointerCapture(event.pointerId);
          drag.current = { pointerId: event.pointerId, startX: event.clientX, startWidth: width };
          setResizing(true);
        }}
        onPointerMove={event => {
          const current = drag.current;
          if (!current || current.pointerId !== event.pointerId) return;
          onWidthChange(clampSidebarWidth(current.startWidth + event.clientX - current.startX));
        }}
        onPointerUp={event => {
          finishResize();
          if (event.currentTarget.hasPointerCapture(event.pointerId)) event.currentTarget.releasePointerCapture(event.pointerId);
        }}
        onPointerCancel={finishResize}
        onLostPointerCapture={finishResize}
        onDoubleClick={() => onWidthChange(clampSidebarWidth(SIDEBAR_DEFAULT_WIDTH))}
        onKeyDown={event => {
          let next: number;
          if (event.key === 'ArrowLeft') next = width - 10;
          else if (event.key === 'ArrowRight') next = width + 10;
          else if (event.key === 'Home') next = SIDEBAR_MIN_WIDTH;
          else if (event.key === 'End') next = sidebarMaxWidth();
          else return;
          event.preventDefault();
          onWidthChange(clampSidebarWidth(next));
        }}
      />
    </aside>
    <Drawer open={drawerOpen} onClose={onDrawerClose} placement="left" width={280} title="对话记录" styles={{ body: { padding: 0 } }} className="mobile-sidebar">{children}</Drawer>
  </>;
}
