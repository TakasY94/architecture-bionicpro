import React, { useState, useEffect } from 'react';

interface YandexProfileData {
  id: string;
  keycloakUserId: string;
  yandexUserId: string;
  email: string;
  firstName: string;
  lastName: string;
  displayName: string;
  avatarUrl: string;
  phoneNumber: string;
  birthdate: string;
  gender: string;
  createdAt: string;
  updatedAt: string;
}

interface UserProfileBadgeProps {
  onProfileLoaded?: (profile: YandexProfileData) => void;
}

const UserProfileBadge: React.FC<UserProfileBadgeProps> = ({ onProfileLoaded }) => {
  const [profile, setProfile] = useState<YandexProfileData | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [profileExists, setProfileExists] = useState<boolean | null>(null);

  // Check if profile exists
  useEffect(() => {
    const checkProfileExists = async () => {
      try {
        const response = await fetch('http://localhost:8081/auth/yandex/profile/exists', {
          credentials: 'include', // Include cookies for session
        });
        
        if (response.ok) {
          const data = await response.json();
          setProfileExists(data.exists);
          
          if (data.exists) {
            fetchProfile();
          } else {
            setLoading(false);
          }
        } else {
          setProfileExists(false);
          setLoading(false);
        }
      } catch (err) {
        console.error('Error checking profile existence:', err);
        setProfileExists(false);
        setLoading(false);
      }
    };

    checkProfileExists();
  }, []);

  const fetchProfile = async () => {
    try {
      const response = await fetch('http://localhost:8081/auth/yandex/profile', {
        credentials: 'include',
      });
      
      if (response.ok) {
        const data = await response.json();
        setProfile(data);
        if (onProfileLoaded) {
          onProfileLoaded(data);
        }
      } else {
        const errorData = await response.json();
        setError(errorData.error || 'Failed to load profile');
      }
    } catch (err) {
      setError('Network error while fetching profile');
      console.error(err);
    } finally {
      setLoading(false);
    }
  };

  const refreshProfile = async () => {
    setLoading(true);
    setError(null);
    await fetchProfile();
  };

  if (loading) {
    return (
      <div className="p-4 border rounded-lg bg-gray-50 animate-pulse">
        <div className="flex items-center space-x-3">
          <div className="w-12 h-12 bg-gray-300 rounded-full"></div>
          <div className="space-y-2">
            <div className="h-4 bg-gray-300 rounded w-32"></div>
            <div className="h-3 bg-gray-300 rounded w-24"></div>
          </div>
        </div>
      </div>
    );
  }

  if (error) {
    return (
      <div className="p-4 border border-red-200 rounded-lg bg-red-50">
        <div className="flex items-center justify-between">
          <div>
            <h3 className="font-medium text-red-800">Error loading profile</h3>
            <p className="text-sm text-red-600">{error}</p>
          </div>
          <button
            onClick={refreshProfile}
            className="px-3 py-1 text-sm bg-red-100 text-red-700 rounded hover:bg-red-200"
          >
            Retry
          </button>
        </div>
      </div>
    );
  }

  if (profileExists === false) {
    return (
      <div className="p-4 border rounded-lg bg-yellow-50">
        <div className="flex items-center">
          <div className="flex-shrink-0">
            <svg className="w-5 h-5 text-yellow-400" fill="currentColor" viewBox="0 0 20 20">
              <path fillRule="evenodd" d="M8.257 3.099c.765-1.36 2.722-1.36 3.486 0l5.58 9.92c.75 1.334-.213 2.98-1.742 2.98H4.42c-1.53 0-2.493-1.646-1.743-2.98l5.58-9.92zM11 13a1 1 0 11-2 0 1 1 0 012 0zm-1-8a1 1 0 00-1 1v3a1 1 0 002 0V6a1 1 0 00-1-1z" clipRule="evenodd" />
            </svg>
          </div>
          <div className="ml-3">
            <h3 className="text-sm font-medium text-yellow-800">No Yandex Profile</h3>
            <p className="text-sm text-yellow-700">
              You are not authenticated via Yandex or no profile data is available.
            </p>
          </div>
        </div>
      </div>
    );
  }

  if (!profile) {
    return null;
  }

  return (
    <div className="p-4 border rounded-lg bg-white shadow-sm">
      <div className="flex items-start justify-between">
        <div className="flex items-center space-x-3">
          {profile.avatarUrl ? (
            <img
              src={profile.avatarUrl}
              alt={profile.displayName || 'User avatar'}
              className="w-12 h-12 rounded-full border"
            />
          ) : (
            <div className="w-12 h-12 bg-gradient-to-br from-red-400 to-yellow-400 rounded-full flex items-center justify-center text-white font-bold">
              {profile.firstName?.[0] || profile.email?.[0] || 'Y'}
            </div>
          )}
          <div>
            <h3 className="font-semibold text-gray-900">
              {profile.displayName || `${profile.firstName} ${profile.lastName}`.trim() || 'Yandex User'}
            </h3>
            <p className="text-sm text-gray-600">{profile.email}</p>
            <div className="flex items-center mt-1">
              <span className="inline-flex items-center px-2 py-0.5 rounded text-xs font-medium bg-red-100 text-red-800">
                <svg className="w-3 h-3 mr-1" fill="currentColor" viewBox="0 0 20 20">
                  <path fillRule="evenodd" d="M12.395 2.553a1 1 0 00-1.45-.385c-.345.23-.614.558-.822.88-.214.33-.403.713-.57 1.116-.334.804-.614 1.768-.84 2.734a31.365 31.365 0 00-.613 3.58 2.64 2.64 0 01-.945-1.067c-.328-.68-.398-1.534-.398-2.654A1 1 0 005.05 6.05 6.981 6.981 0 003 11a7 7 0 1011.95-4.95c-.592-.591-.98-.985-1.348-1.467-.363-.476-.724-1.063-1.207-2.03zM12.12 15.12A3 3 0 017 13s.879.5 2.5.5c0-1 .5-4 1.25-4.5.5 1 .786 1.293 1.371 1.879A2.99 2.99 0 0113 13a2.99 2.99 0 01-.879 2.121z" clipRule="evenodd" />
                </svg>
                Yandex ID
              </span>
              {profile.yandexUserId && (
                <span className="ml-2 text-xs text-gray-500">ID: {profile.yandexUserId}</span>
              )}
            </div>
          </div>
        </div>
        <button
          onClick={refreshProfile}
          className="p-1 text-gray-400 hover:text-gray-600"
          title="Refresh profile"
        >
          <svg className="w-5 h-5" fill="none" stroke="currentColor" viewBox="0 0 24 24">
            <path strokeLinecap="round" strokeLinejoin="round" strokeWidth={2} d="M4 4v5h.582m15.356 2A8.001 8.001 0 004.582 9m0 0H9m11 11v-5h-.581m0 0a8.003 8.003 0 01-15.357-2m15.357 2H15" />
          </svg>
        </button>
      </div>
      
      {profile.phoneNumber || profile.birthdate || profile.gender ? (
        <div className="mt-4 pt-4 border-t border-gray-100">
          <h4 className="text-xs font-semibold text-gray-500 uppercase tracking-wider mb-2">
            Additional Information
          </h4>
          <div className="grid grid-cols-2 gap-2">
            {profile.phoneNumber && (
              <div>
                <p className="text-xs text-gray-500">Phone</p>
                <p className="text-sm">{profile.phoneNumber}</p>
              </div>
            )}
            {profile.birthdate && (
              <div>
                <p className="text-xs text-gray-500">Birthdate</p>
                <p className="text-sm">{profile.birthdate}</p>
              </div>
            )}
            {profile.gender && (
              <div>
                <p className="text-xs text-gray-500">Gender</p>
                <p className="text-sm capitalize">{profile.gender}</p>
              </div>
            )}
          </div>
        </div>
      ) : null}
      
      <div className="mt-4 pt-4 border-t border-gray-100">
        <p className="text-xs text-gray-500">
          Profile synced: {new Date(profile.updatedAt).toLocaleDateString()}
        </p>
      </div>
    </div>
  );
};

export default UserProfileBadge;