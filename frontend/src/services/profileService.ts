import api from './api';
import { mockGetProfile } from './mockData';
import { mapUserProfile, unwrapData } from './mappers';
import type { User } from '@/types';

const USE_MOCK = import.meta.env.VITE_USE_MOCK === 'true';

export async function getProfile(): Promise<User> {
  if (USE_MOCK) return mockGetProfile();
  const { data } = await api.get('/profile');
  return mapUserProfile(unwrapData<Record<string, unknown>>(data));
}

export interface UpdateProfilePayload {
  firstName?: string;
  lastName?: string;
  phone?: string;
  location?: string;
  bio?: string;
  avatarUrl?: string;
}

export async function updateProfile(payload: UpdateProfilePayload): Promise<User> {
  if (USE_MOCK) {
    await new Promise((r) => setTimeout(r, 600));
    return { ...(await mockGetProfile()), ...payload };
  }
  const { data } = await api.put('/profile', payload);
  return mapUserProfile(unwrapData<Record<string, unknown>>(data));
}

export interface ChangePasswordPayload {
  currentPassword: string;
  newPassword: string;
}

export async function changePassword(payload: ChangePasswordPayload): Promise<void> {
  if (USE_MOCK) {
    await new Promise((r) => setTimeout(r, 600));
    return;
  }
  await api.put('/auth/password', payload);
}

export async function deleteAccount(): Promise<void> {
  if (USE_MOCK) {
    await new Promise((r) => setTimeout(r, 600));
    return;
  }
  await api.delete('/profile');
  await api.delete('/auth/me');
}

export async function getPreferences(): Promise<Record<string, string>> {
  if (USE_MOCK) return { email: 'true', booking: 'true', chat: 'true' };
  const { data } = await api.get('/users/me/preferences');
  return unwrapData<Record<string, string>>(data) || {};
}

export async function updatePreferences(preferences: Record<string, string>): Promise<Record<string, string>> {
  if (USE_MOCK) return preferences;
  const { data } = await api.put('/users/me/preferences', { preferences });
  return unwrapData<Record<string, string>>(data) || preferences;
}

export default { getProfile, updateProfile, changePassword, deleteAccount, getPreferences, updatePreferences };
