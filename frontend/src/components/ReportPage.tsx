import React, { useState } from 'react';

interface ReportPageProps {
  onLogout: () => void;
}

interface ReportData {
  period: {
    start: string;
    end: string;
  };
  daysWorn: number;
  totalDays: number;
  averageDailyWearHours: number;
  totalUsageHours: number;
  totalSteps: number;
  averageBatteryLevel: number;
  maxTemperature: number;
  errorCount: number;
  errorSeverity: string;
  fallIncidents: number;
  prosthesisType: string;
  progressNote: string;
  calculatedAt: string;
}

const ReportPage: React.FC<ReportPageProps> = ({ onLogout }) => {
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [report, setReport] = useState<ReportData | null>(null);

  const fetchReport = async () => {
    try {
      setLoading(true);
      setError(null);

      // Step 1: Get JWT token from auth service
      const tokenResponse = await fetch(`${process.env.REACT_APP_API_URL}/auth/token`, {
        credentials: 'include'
      });

      if (!tokenResponse.ok) {
        if (tokenResponse.status === 401) {
          setError('Authentication required. Please log in again.');
        } else {
          setError(`Failed to get token: ${tokenResponse.status} ${tokenResponse.statusText}`);
        }
        setLoading(false);
        return;
      }

      const tokenData = await tokenResponse.json();
      const accessToken = tokenData.access_token;
      if (!accessToken) {
        setError('No access token received from auth service');
        setLoading(false);
        return;
      }

      // Step 2: Use token to fetch report
      const response = await fetch(`${process.env.REACT_APP_REPORTS_API_URL}/reports/me`, {
        headers: {
          'Authorization': `Bearer ${accessToken}`
        },
        credentials: 'include' // still include cookies for session if needed
      });

      if (response.ok) {
        const responseData = await response.json();
        // The backend returns a wrapped object with 'report' and 'cacheMetadata'
        if (responseData.report) {
          setReport(responseData.report);
        } else {
          setError('Invalid report response format');
        }
      } else {
        if (response.status === 401) {
          setError('Authentication required. Please log in again.');
        } else if (response.status === 403) {
          setError('You do not have permission to view this report.');
        } else if (response.status === 404) {
          setError('Report not found for your account.');
        } else {
          setError(`Failed to fetch report: ${response.status} ${response.statusText}`);
        }
      }
    } catch (err) {
      setError(err instanceof Error ? err.message : 'An error occurred');
    } finally {
      setLoading(false);
    }
  };

  const formatDate = (dateStr: string | null | undefined) => {
    if (!dateStr) return 'N/A';
    const date = new Date(dateStr);
    return date.toLocaleDateString('ru-RU', { day: 'numeric', month: 'long', year: 'numeric' });
  };

  return (
    <div className="flex flex-col items-center justify-center min-h-screen bg-gray-100 p-4">
      <div className="w-full max-w-6xl">
        <div className="flex justify-between items-center mb-6">
          <h1 className="text-2xl font-bold">Usage Reports</h1>
          <button
            onClick={onLogout}
            className="px-4 py-2 bg-red-500 text-white rounded hover:bg-red-600"
          >
            Logout
          </button>
        </div>

        <div className="grid grid-cols-1 gap-6">
          {/* Report actions and display */}
          <div>
            <div className="p-6 bg-white rounded-lg shadow-md">
              <h2 className="text-lg font-semibold mb-4">Report Actions</h2>
              
              <div className="mb-6 p-4 bg-blue-50 rounded-lg">
                <h3 className="font-medium text-blue-800 mb-2">Get Usage Report</h3>
                <p className="text-sm text-blue-700 mb-4">
                  Retrieve your usage statistics for the last 30 days. This requires authentication.
                </p>
                <button
                  onClick={fetchReport}
                  disabled={loading}
                  className={`px-4 py-2 bg-blue-500 text-white rounded hover:bg-blue-600 ${
                    loading ? 'opacity-50 cursor-not-allowed' : ''
                  }`}
                >
                  {loading ? 'Loading Report...' : 'Get Report'}
                </button>
              </div>

              {error && (
                <div className="mt-4 p-4 bg-red-100 text-red-700 rounded">
                  {error}
                </div>
              )}

              {report && (
                <div className="mt-6 p-6 bg-green-50 rounded-lg">
                  <h3 className="text-xl font-bold mb-4">Your Report for the Last 30 Days</h3>
                  <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
                    <div className="p-3 bg-white rounded shadow">
                      <p className="text-sm text-gray-500">Period</p>
                      <p className="font-semibold">
                        {report.period ? `${formatDate(report.period.start)} – ${formatDate(report.period.end)}` : 'N/A'}
                      </p>
                    </div>
                    <div className="p-3 bg-white rounded shadow">
                      <p className="text-sm text-gray-500">Prosthesis Type</p>
                      <p className="font-semibold">{report.prosthesisType ?? 'N/A'}</p>
                    </div>
                    <div className="p-3 bg-white rounded shadow">
                      <p className="text-sm text-gray-500">Days Worn</p>
                      <p className="font-semibold">{report.daysWorn ?? 0} out of {report.totalDays ?? 30} days</p>
                    </div>
                    <div className="p-3 bg-white rounded shadow">
                      <p className="text-sm text-gray-500">Average Daily Wear</p>
                      <p className="font-semibold">{(report.averageDailyWearHours ?? 0).toFixed(1)} hours/day</p>
                    </div>
                    <div className="p-3 bg-white rounded shadow">
                      <p className="text-sm text-gray-500">Total Active Time</p>
                      <p className="font-semibold">{(report.totalUsageHours ?? 0).toFixed(0)} hours</p>
                    </div>
                    <div className="p-3 bg-white rounded shadow">
                      <p className="text-sm text-gray-500">Steps Taken</p>
                      <p className="font-semibold">{(report.totalSteps ?? 0).toLocaleString()}</p>
                    </div>
                    <div className="p-3 bg-white rounded shadow">
                      <p className="text-sm text-gray-500">Average Battery Level</p>
                      <p className="font-semibold">{(report.averageBatteryLevel ?? 0).toFixed(0)}%</p>
                    </div>
                    <div className="p-3 bg-white rounded shadow">
                      <p className="text-sm text-gray-500">Max Temperature</p>
                      <p className="font-semibold">{(report.maxTemperature ?? 0).toFixed(1)} °C</p>
                    </div>
                    <div className="p-3 bg-white rounded shadow">
                      <p className="text-sm text-gray-500">Errors</p>
                      <p className="font-semibold">{report.errorCount ?? 0} ({report.errorSeverity ?? 'unknown'})</p>
                    </div>
                    <div className="p-3 bg-white rounded shadow">
                      <p className="text-sm text-gray-500">Falls Detected</p>
                      <p className="font-semibold">{report.fallIncidents ?? 0}</p>
                    </div>
                  </div>
                  {report.progressNote && (
                    <div className="mt-6 p-4 bg-yellow-50 rounded">
                      <p className="text-sm text-gray-700"><strong>Progress Note:</strong> {report.progressNote}</p>
                    </div>
                  )}
                  <p className="mt-4 text-xs text-gray-500">Report calculated at {new Date(report.calculatedAt).toLocaleString()}</p>
                </div>
              )}

              <div className="mt-6 pt-6 border-t border-gray-200">
                <h3 className="font-medium text-gray-700 mb-2">Authentication Information</h3>
                <p className="text-sm text-gray-600">
                  You are authenticated via Keycloak. If you used Yandex ID, your profile data has been
                  saved to the database and is available to the prosthesis service.
                </p>
              </div>
            </div>
          </div>
        </div>
      </div>
    </div>
  );
};

export default ReportPage;
