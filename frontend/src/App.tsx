import React, { useState, useEffect } from 'react';
import LoginForm from './components/LoginForm';
import OAuthLoginButton from './components/OAuthLoginButton';
import CallbackPage from './components/CallbackPage';
import ReportPage from './components/ReportPage';
import { BrowserRouter as Router, Routes, Route, Navigate } from 'react-router-dom';

const App: React.FC = () => {
  const [authenticated, setAuthenticated] = useState(false);
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    // Check if user is already authenticated via session
    const checkAuth = async () => {
      try {
        const response = await fetch(`${process.env.REACT_APP_API_URL}/auth/validate`, {
          method: 'GET',
          credentials: 'include',
        });
        
        if (response.ok) {
          setAuthenticated(true);
        } else {
          setAuthenticated(false);
        }
      } catch (error) {
        console.error('Auth check failed:', error);
        setAuthenticated(false);
      } finally {
        setLoading(false);
      }
    };

    checkAuth();
  }, []);

  const handleLogin = () => {
    setAuthenticated(true);
  };

  const handleLogout = async () => {
    try {
      await fetch(`${process.env.REACT_APP_API_URL}/auth/logout`, {
        method: 'POST',
        credentials: 'include',
      });
    } catch (error) {
      console.error('Logout error:', error);
    }
    // Clear PKCE code verifier from session storage
    sessionStorage.removeItem('pkce_code_verifier');
    
    // Also redirect to Keycloak logout endpoint to clear SSO session cookies
    const keycloakLogoutUrl = `http://localhost:8080/realms/reports-realm/protocol/openid-connect/logout?redirect_uri=${encodeURIComponent('http://localhost:3000')}`;
    window.location.href = keycloakLogoutUrl;
    
    // Note: setAuthenticated(false) will be handled after redirect
  };

  if (loading) {
    return (
      <div className="flex items-center justify-center min-h-screen">
        <div className="text-xl">Loading...</div>
      </div>
    );
  }

  return (
    <Router>
      <div className="App">
        <Routes>
          <Route path="/callback" element={
            <CallbackPage onLogin={handleLogin} />
          } />
          <Route path="/" element={
            authenticated ? (
              <ReportPage onLogout={handleLogout} />
            ) : (
              <OAuthLoginButton onLogin={handleLogin} />
            )
          } />
          <Route path="*" element={<Navigate to="/" />} />
        </Routes>
      </div>
    </Router>
  );
};

export default App;
