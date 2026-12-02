import { ApiError, AuthError } from '@manabandhu/core';

type ConversationQuery = 'conversation' | 'messages' | 'participants';

export function conversationQueryKey(
  query: ConversationQuery,
  conversationId: string,
  accountId: string,
) {
  return ['chat', query, conversationId, accountId] as const;
}

export function isConversationUnavailable(error: unknown): boolean {
  return (
    error instanceof AuthError ||
    (error instanceof ApiError && [401, 403, 404].includes(error.status))
  );
}

export function retryConversationQuery(failureCount: number, error: unknown): boolean {
  // TanStack passes zero for the first failure. Keep the app's two retries for other errors.
  return failureCount < 2 && !isConversationUnavailable(error);
}
