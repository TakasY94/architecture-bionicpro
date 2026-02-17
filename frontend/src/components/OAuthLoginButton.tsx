import React from 'react';

interface OAuthLoginButtonProps {
  onLogin: () => void;
}

// Helper function to generate a random string for PKCE
const generateRandomString = (length: number): string => {
  const possible = 'ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-._~';
  let text = '';
  for (let i = 0; i < length; i++) {
    text += possible.charAt(Math.floor(Math.random() * possible.length));
  }
  return text;
};

// Helper function to generate code challenge from code verifier
const generateCodeChallenge = async (codeVerifier: string): Promise<string> => {
  const encoder = new TextEncoder();
  const data = encoder.encode(codeVerifier);
  const digest = await crypto.subtle.digest('SHA-256', data);
  
  // Convert digest to base64url
  const digestArray = new Uint8Array(digest);
  const base64 = btoa(String.fromCharCode.apply(null, Array.from(digestArray)));
  return base64
    .replace(/\+/g, '-')
    .replace(/\//g, '_')
    .replace(/=/g, '');
};

const OAuthLoginButton: React.FC<OAuthLoginButtonProps> = ({ onLogin }) => {
  const handleOAuthLogin = async (identityProvider?: string) => {
    const keycloakUrl = 'http://localhost:8080';
    const realm = 'reports-realm';
    const clientId = 'bionicpro-auth';
    const redirectUri = encodeURIComponent('http://localhost:3000/callback');
    
    // Generate PKCE code verifier and challenge
    const codeVerifier = generateRandomString(64);
    const codeChallenge = await generateCodeChallenge(codeVerifier);
    
    // Store code verifier in session storage for later use
    sessionStorage.setItem('pkce_code_verifier', codeVerifier);
    
    // Build base URL
    let authUrl = `${keycloakUrl}/realms/${realm}/protocol/openid-connect/auth?` +
      `client_id=${clientId}` +
      `&redirect_uri=${redirectUri}` +
      `&response_type=code` +
      `&code_challenge=${encodeURIComponent(codeChallenge)}` +
      `&code_challenge_method=S256` +
      `&prompt=login` +
      `&max_age=0`;
    
    // Add scope: for regular Keycloak login, include openid scope
    // For Yandex, don't send scope parameter - let Keycloak use its defaultScope
    if (identityProvider !== 'yandex') {
      authUrl += `&scope=openid`;
    }
    
    // Add identity provider hint if specified
    if (identityProvider) {
      authUrl += `&kc_idp_hint=${identityProvider}`;
    }
    
    window.location.href = authUrl;
  };

  return (
    <div className="flex flex-col items-center justify-center min-h-screen bg-gray-100">
      <div className="p-8 bg-white rounded-lg shadow-md w-full max-w-md">
        <h2 className="text-2xl font-bold mb-6 text-center">Login Options</h2>
        <p className="mb-6 text-gray-600 text-center">
          Choose your authentication method. You will be redirected to Keycloak for authentication.
        </p>
        
        <div className="space-y-4">
          <div className="border rounded-lg p-4 bg-gray-50">
            <h3 className="font-semibold mb-2">Keycloak Login</h3>
            <p className="text-sm text-gray-600 mb-4">
              Use your Keycloak credentials with Two-Factor Authentication (OTP).
              If this is your first login, you will need to set up Google Authenticator or FreeOTP.
            </p>
            <button
              onClick={() => handleOAuthLogin()}
              className="w-full px-4 py-3 bg-blue-600 text-white rounded-lg hover:bg-blue-700 focus:outline-none focus:ring-2 focus:ring-blue-500 focus:ring-offset-2"
            >
              Login with Keycloak
            </button>
          </div>
          
          <div className="border rounded-lg p-4 bg-gray-50">
            <h3 className="font-semibold mb-2">Yandex ID Login</h3>
            <p className="text-sm text-gray-600 mb-4">
              Authenticate using your Yandex account. You will be redirected to Yandex's consent screen
              where you can grant permission to access your profile information.
            </p>
            <button
              onClick={() => handleOAuthLogin('yandex')}
              className="w-full px-4 py-3 bg-red-600 text-white rounded-lg hover:bg-red-700 focus:outline-none focus:ring-2 focus:ring-red-500 focus:ring-offset-2"
            >
              Login with Yandex ID
            </button>
          </div>
        </div>
        
        <div className="mt-6 pt-6 border-t border-gray-200">
          <p className="text-sm text-gray-500 text-center">
            After successful authentication, you will be redirected back to the application.
          </p>
        </div>
      </div>
    </div>
  );
};

export default OAuthLoginButton;