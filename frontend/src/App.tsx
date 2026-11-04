import { useState } from 'react';
import { BrowserRouter, Routes, Route, Navigate, useLocation } from 'react-router-dom';
import { AppProvider, useApp } from './context/AppContext';
import { Login } from './pages/auth/Login';
import { Register } from './pages/auth/Register';
import { AppLayout, type Tab } from './components/layout/AppLayout';
import { Dashboard } from './pages/Dashboard';
import { MyFiles } from './pages/MyFiles';
import { Shared } from './pages/Shared';
import { RecycleBin } from './pages/RecycleBin';
import { Settings } from './pages/Settings';
import { PublicLink } from './pages/PublicLink';

function activeTab(path: string): Tab {
  if (path.startsWith('/dashboard')) return 'dashboard';
  if (path.startsWith('/shared')) return 'shared';
  if (path.startsWith('/trash')) return 'trash';
  if (path.startsWith('/settings')) return 'settings';
  return 'files';
}

function AuthenticatedApp() {
  const location = useLocation();
  return (
    <AppLayout activeTab={activeTab(location.pathname)}>
      <Routes>
        <Route path="/" element={<Navigate to="/files" replace />} />
        <Route path="/dashboard" element={<Dashboard />} />
        <Route path="/files" element={<MyFiles />} />
        <Route path="/files/:folderId" element={<MyFiles />} />
        <Route path="/shared" element={<Shared />} />
        <Route path="/trash" element={<RecycleBin />} />
        <Route path="/settings" element={<Settings />} />
        <Route path="*" element={<Navigate to="/files" replace />} />
      </Routes>
    </AppLayout>
  );
}

function AppContent() {
  const { user, isLoading } = useApp();
  const [authView, setAuthView] = useState<'login' | 'register'>('login');
  const location = useLocation();

  // pagina de link public e accesibilă fără cont
  if (location.pathname.startsWith('/s/')) {
    return (
      <Routes>
        <Route path="/s/:token" element={<PublicLink />} />
      </Routes>
    );
  }

  if (isLoading) {
    return (
      <div className="min-h-screen flex items-center justify-center bg-slate-50">
        <div className="w-8 h-8 border-4 border-blue-600 border-t-transparent rounded-full animate-spin" />
      </div>
    );
  }

  if (!user) {
    return authView === 'login'
      ? <Login onNavigateToRegister={() => setAuthView('register')} />
      : <Register onNavigateToLogin={() => setAuthView('login')} />;
  }

  return <AuthenticatedApp />;
}

export default function App() {
  return (
    <BrowserRouter>
      <AppProvider>
        <AppContent />
      </AppProvider>
    </BrowserRouter>
  );
}
