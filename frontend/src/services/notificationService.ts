import api from './api';
import { unwrapData } from './mappers';
import type { Notification } from '@/types';

export async function getNotifications(): Promise<Notification[]> {
  try {
    const { data } = await api.get('/bookings/notifications');
    const items = unwrapData<Record<string, unknown>[]>(data);
    if (!Array.isArray(items)) return [];
    return items.map((raw) => ({
      id: String(raw.id || ''),
      type: (raw.type as Notification['type']) || 'booking',
      title: String(raw.title || 'Notification'),
      body: String(raw.body || ''),
      read: Boolean(raw.read || raw.isRead),
      createdAt: String(raw.createdAt || new Date().toISOString()),
    }));
  } catch (err) {
    console.warn('Failed to fetch notifications:', err);
    return [];
  }
}

export async function getUnreadCount(): Promise<number> {
  try {
    const { data } = await api.get('/bookings/notifications/unread-count');
    return Number(unwrapData<number>(data) || 0);
  } catch {
    return 0;
  }
}

export async function markAsRead(id: string): Promise<void> {
  try {
    await api.patch(`/bookings/notifications/${id}/read`);
  } catch (err) {
    console.warn('Failed to mark notification as read:', err);
  }
}

export async function markAllAsRead(): Promise<void> {
  try {
    await api.patch('/bookings/notifications/read-all');
  } catch (err) {
    console.warn('Failed to mark all notifications as read:', err);
  }
}

export default {
  getNotifications,
  getUnreadCount,
  markAsRead,
  markAllAsRead,
};
