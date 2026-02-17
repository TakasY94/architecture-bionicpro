import React, { useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';

interface CallbackPageProps {
  onLogin: () => void;
}

const CallbackPage: React.FC<CallbackPageProps> = ({ onLogin }) => {
  const [error, setError] = useState<string | null>(null);
  const [loading, setLoading] = useState(true);
  const navigate = useNavigate();

  useEffect(() => {
    const handleCallback = async () => {
      const urlParams = new URLSearchParams(window.location.search);
      const code = urlParams.get('code');
      const error = urlParams.get('error');
      const errorDescription = urlParams.get('error_description');

      if (error) {
        setError(errorDescription || `Authentication error: ${error}`);
        setLoading(false);
        return;
      }

      if (!code) {
        setError('No authorization code received');
        setLoading(false);
        return;
      }

      try {
        // Get PKCE code verifier from session storage
        const codeVerifier = sessionStorage.getItem('pkce_code_verifier');
        
        const response = await fetch(`${process.env.REACT_APP_API_URL}/auth/callback?code=${code}&code_verifier=${codeVerifier}`, {
          method: 'GET',
          credentials: 'include',
        });

        if (response.ok) {
          // Successfully authenticated
          onLogin();
          // Clear PKCE code verifier after successful use
          sessionStorage.removeItem('pkce_code_verifier');
          // Navigate to home page
          navigate('/');
        } else {
          const errorText = await response.text();
          setError(`Authentication failed: ${errorText}`);
        }
      } catch (err) {
        setError('Network error during authentication');
        console.error(err);
      } finally {
        setLoading(false);
      }
    };

    handleCallback();
  }, [onLogin, navigate]);

  if (loading) {
    return (
      <div className="flex flex-col items-center justify-center min-h-screen bg-gray-100">
        <div className="p-8 bg-white rounded-lg shadow-md">
          <h2 className="text-2xl font-bold mb-4">Completing authentication...</h2>
          <div className="flex items-center justify-center">
            <div className="animate-spin rounded-full h-8 w-8 border-b-2 border-blue-600"></div>
            <span className="ml-3">Processing OAuth callback</span>
          </div>
        </div>
      </div>
    );
  }

  if (error) {
    return (
      <div className="flex flex-col items-center justify-center min-h-screen bg-gray-100">
        <div className="p-8 bg-white rounded-lg shadow-md">
          <h2 className="text-2xl font-bold mb-4 text-red-600">Authentication Error</h2>
          <p className="mb-6 text-gray-700">{error}</p>
          <button
            onClick={() => window.location.href = '/'}
            className="px-4 py-2 bg-blue-600 text-white rounded hover:bg-blue-700"
          >
            Return to Login
          </button>
        </div>
      </div>
    );
  }

  return null;
};

export default CallbackPage;