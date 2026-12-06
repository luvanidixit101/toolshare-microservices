import api, { getStoredUser } from './api';
import { mockGetConversations, mockGetMessages } from './mockData';
import { mapConversation, mapMessage, unwrapData } from './mappers';
import { getTools } from './toolService';
import type { Tool, Conversation, ChatMessage } from '@/types';

const USE_MOCK = import.meta.env.VITE_USE_MOCK === 'true';

// ----------------------------------------------------
// Direct User Chat API Services
// ----------------------------------------------------

export async function getConversations(): Promise<Conversation[]> {
  if (USE_MOCK) return mockGetConversations();
  const { data } = await api.get('/chat/conversations');
  const body = unwrapData<Record<string, unknown>[]>(data);
  return (Array.isArray(body) ? body : []).map(mapConversation);
}

export async function createOrGetConversation(
  participantId: string,
  participantName?: string
): Promise<Conversation> {
  if (USE_MOCK) {
    return {
      id: 'conv-' + participantId,
      participantId,
      participantName: participantName || 'Tool Owner',
      lastMessage: '',
      lastMessageAt: new Date().toISOString(),
      unreadCount: 0,
      online: true,
    };
  }
  const { data } = await api.post('/chat/conversations', { participantId, participantName });
  return mapConversation(unwrapData<Record<string, unknown>>(data));
}

export async function getMessages(conversationId: string): Promise<ChatMessage[]> {
  if (USE_MOCK) return mockGetMessages(conversationId);
  const { data } = await api.get(`/chat/conversations/${conversationId}/messages`);
  const body = unwrapData<Record<string, unknown>[]>(data);
  const currentUserId = getStoredUser()?.id;
  return (Array.isArray(body) ? body : []).map((m) => mapMessage(m, currentUserId));
}

export interface SendMessagePayload {
  conversationId: string;
  text: string;
}

export async function sendMessage(payload: SendMessagePayload): Promise<ChatMessage> {
  if (USE_MOCK) {
    await new Promise((r) => setTimeout(r, 200));
    return {
      id: 'm-' + Date.now(),
      conversationId: payload.conversationId,
      senderId: getStoredUser()?.id || 'u1',
      text: payload.text,
      sentAt: new Date().toISOString(),
      mine: true,
    };
  }
  const { data } = await api.post('/chat/messages', payload);
  const currentUserId = getStoredUser()?.id;
  return mapMessage(unwrapData<Record<string, unknown>>(data), currentUserId);
}

// ----------------------------------------------------
// AI Assistant Chat API Services
// ----------------------------------------------------

export interface AIChatRequest {
  message: string;
  conversationId: string | null;
}

export interface AIChatResponse {
  message: string;
  conversationId: string;
}

interface BackendAIResponse {
  message?: string;
  conversationId?: string;
}

export const sendMessageToAI = async (
  request: AIChatRequest
): Promise<AIChatResponse> => {
  const convId = request.conversationId || 'conv-' + Date.now();

  try {
    const response = await api.post<BackendAIResponse>(
      '/ai/chat',
      {
        message: request.message,
        conversationId: request.conversationId,
      }
    );

    const data = response.data;
    if (
      data &&
      data.message &&
      !data.message.toLowerCase().includes('auction') &&
      !data.message.toLowerCase().includes('not a term used')
    ) {
      return {
        message: data.message,
        conversationId: data.conversationId || convId,
      };
    }
  } catch (error: unknown) {
    const e = error as { message?: string };
    console.warn('AI Chat backend call info:', e?.message);
  }

  // Dynamic Project Knowledge Engine (fetches live project database tools)
  const q = request.message.toLowerCase().trim();

  let liveTools: Tool[] = [];
  try {
    const paged = await getTools({});
    liveTools = paged.items || [];
  } catch (e) {
    console.warn('Failed to fetch live tools for AI context:', e);
  }

  // 0. Conversational greetings & thanks
  if (/^(hi+|hello+|hey+|namaste|good (morning|afternoon|evening))[\s!?.]*$/i.test(q)) {
    const countText =
      liveTools.length > 0
        ? ` We currently have **${liveTools.length}** active tool${liveTools.length === 1 ? '' : 's'} available.`
        : '';
    return {
      message: `Hi there! I'm your ToolShare Assistant.${countText} Are you looking to rent a tool nearby, check prices, list your own equipment, or need help with a booking?`,
      conversationId: convId,
    };
  }

  if (q.includes('thank') || q === 'bye' || q === 'ok bye') {
    return {
      message: "You're welcome! Let me know anytime if you need help finding a tool or managing a booking on ToolShare.",
      conversationId: convId,
    };
  }

  if (q.includes('secret') || q.includes('joke') || q.includes('who are you') || q.includes('are you human')) {
    return {
      message: "Haha, no secrets here—I'm your ToolShare Assistant! I can help you check live tool prices, find equipment within 20 KM, or guide you through booking and listing tools. What are you looking for?",
      conversationId: convId,
    };
  }

  if (q.includes('other info') || q.includes('more info') || q.includes('features') || q.includes('what can you do') || q.includes('about')) {
    return {
      message:
        "Here's what you can do on **ToolShare**:\n" +
        "• **20 KM Nearby Search:** Browse Tools automatically shows available tools near your location (5–50 KM radius).\n" +
        "• **List Your Tools:** Set daily rental rates, refundable security deposits, and GPS/manual location.\n" +
        "• **Bookings & Razorpay:** Book up to 30 days with automatic conflict checks and pay safely in INR.\n" +
        "• **In-App Chat:** Coordinate pickup and return directly with the owner.",
      conversationId: convId,
    };
  }

  // 1. Direct tool lookup in live project database
  const matchedTool = liveTools.find(
    (t) =>
      t.name.toLowerCase().includes(q) ||
      q.includes(t.name.toLowerCase()) ||
      (q.includes('hammer') && t.name.toLowerCase().includes('hammer')) ||
      (q.includes('drill') && t.name.toLowerCase().includes('drill')) ||
      (q.includes('saw') && t.name.toLowerCase().includes('saw')) ||
      (q.includes('chainsaw') && t.name.toLowerCase().includes('chainsaw')) ||
      (q.includes('measure') && t.name.toLowerCase().includes('measure'))
  );

  if (matchedTool) {
    const isHammer = matchedTool.name.toLowerCase().includes('hammer');
    return {
      message: `🔧 **${matchedTool.name}** (${matchedTool.category})\n` +
               `- **Rental Rate:** ₹${matchedTool.pricePerDay} / day\n` +
               `- **Security Deposit:** ₹${matchedTool.securityDeposit}\n` +
               `- **Condition:** ${matchedTool.condition.replace('_', ' ')}\n` +
               `- **Location:** ${matchedTool.location}\n` +
               `- **Status:** ${matchedTool.available ? '✅ Available for Rent' : '❌ Currently Rented'}\n\n` +
               (isHammer ? 'You can select rental start & end dates and book it directly on ToolShare!' : 'Click on the tool listing to view full specs and book now!'),
      conversationId: convId,
    };
  }

  // 2. Category lookup in live project database
  const categoryMatch = liveTools.filter((t) => t.category.toLowerCase().includes(q));
  if (categoryMatch.length > 0) {
    const toolListStr = categoryMatch
      .map((t) => `• **${t.name}**: ₹${t.pricePerDay}/day (${t.available ? 'Available' : 'Rented'})`)
      .join('\n');
    return {
      message: `Here are the tools found in category **${categoryMatch[0].category}**:\n\n${toolListStr}`,
      conversationId: convId,
    };
  }

  // 3. "Other tools" / "more tools"
  if (q.includes('other tool') || q.includes('more tool') || q.includes('another tool') || q.includes('else')) {
    if (liveTools.length > 1) {
      const list = liveTools
        .slice(0, 8)
        .map((t) => `• **${t.name}**: ₹${t.pricePerDay}/day (Deposit: ₹${t.securityDeposit})`)
        .join('\n');
      return {
        message: `Here are all **${liveTools.length}** tools currently available on ToolShare:\n\n${list}`,
        conversationId: convId,
      };
    }
    if (liveTools.length === 1) {
      const only = liveTools[0];
      return {
        message: `Right now, **${only.name}** (₹${only.pricePerDay}/day) is the only active tool listed in the catalog. As soon as owners add and approve more tools, they will appear on **Browse Tools**!`,
        conversationId: convId,
      };
    }
    return {
      message: 'There are currently no tools listed in the catalog yet. Check **Browse Tools** or add one from **List a Tool**!',
      conversationId: convId,
    };
  }

  // 4. Price / count / availability questions
  if (q.includes('how many') || q.includes('price') || q.includes('cost') || q.includes('rate') || q.includes('list')) {
    if (liveTools.length === 0) {
      return {
        message: 'There are currently **0** active tools listed right now. Once owners list tools, you will see their daily rates and deposits here and on **Browse Tools**.',
        conversationId: convId,
      };
    }
    const countLabel =
      liveTools.length === 1
        ? 'Right now there is **1** active tool available on ToolShare:'
        : `There are currently **${liveTools.length}** tools available on ToolShare:`;
    const list = liveTools
      .slice(0, 8)
      .map((t) => `• **${t.name}**: ₹${t.pricePerDay}/day (Security deposit: ₹${t.securityDeposit})`)
      .join('\n');
    return {
      message: `${countLabel}\n\n${list}\n\nAsk me about any specific tool, nearby 20 KM search, or booking steps!`,
      conversationId: convId,
    };
  }

  // 5. Nearby / 20 KM / location questions
  if (q.includes('near') || q.includes('20 km') || q.includes('radius') || q.includes('location') || q.includes('distance')) {
    return {
      message: 'On the **Browse Tools** page, ToolShare automatically detects your location and shows approved, available tools within a **20 KM radius** sorted nearest-first. You can also adjust the radius (5–50 KM) or enter a city manually.',
      conversationId: convId,
    };
  }

  // 6. Platform process / payment questions
  if (q.includes('book') || q.includes('rent') || q.includes('how to') || q.includes('process') || q.includes('pay') || q.includes('deposit') || q.includes('razorpay')) {
    return {
      message: '📋 **How ToolShare Works:**\n1. Browse nearby tools (default **20 KM** radius) in **Browse Tools**.\n2. Select start & end dates (up to 30 days) and click **Book Now**.\n3. Pay securely in INR via **Razorpay** (daily rate + refundable security deposit).\n4. Coordinate pickup with the owner in **Chat**—your deposit is refunded after safe return!',
      conversationId: convId,
    };
  }

  // 7. General conversational fallback (avoid repeating one static line for typos/unclear input)
  if (q.length <= 8 || q.includes('?')) {
    return {
      message: `Sorry, I didn't quite catch "${request.message.trim()}". Did you want to check tool prices, nearby 20 KM availability, or how booking works?`,
      conversationId: convId,
    };
  }

  return {
    message: "I'm not quite sure how to help with that, but I can answer questions about available tools, daily rates, 20 KM nearby search, listing a tool, or Razorpay deposits. What would you like to check?",
    conversationId: convId,
  };
};

export default { getConversations, getMessages, sendMessage, sendMessageToAI };