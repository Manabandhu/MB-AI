import { formatDate } from '@manabandhu/core';
import { useQuery } from '@tanstack/react-query';
import { type Href, useLocalSearchParams } from 'expo-router';
import { useState } from 'react';
import { Image } from 'react-native';
import { XStack, YStack } from 'tamagui';
import { useAuthStore } from '@/lib/authStore';
import { getConversation, getParticipants, listMessages } from '@/modules/chat/api';
import {
  conversationTitle,
  conversationTypeLabel,
  isHttpUrl,
  participantLabel,
  roleLabel,
} from '@/modules/chat/utils/chatFormat';
import {
  conversationQueryKey,
  isConversationUnavailable,
  retryConversationQuery,
} from '@/modules/chat/utils/conversationQueries';
import { ReportSheet } from '@/modules/safety';
import { AppButton } from '@/modules/shared/ui/AppButton';
import { AppText } from '@/modules/shared/ui/AppText';
import { Avatar } from '@/modules/shared/ui/Avatar';
import { Card } from '@/modules/shared/ui/Card';
import { EmptyState } from '@/modules/shared/ui/EmptyState';
import { ErrorState } from '@/modules/shared/ui/ErrorState';
import { LoadingState } from '@/modules/shared/ui/LoadingState';
import { PersonRow } from '@/modules/shared/ui/PersonRow';
import { Screen } from '@/modules/shared/ui/Screen';
import { ScreenHeader } from '@/modules/shared/ui/ScreenHeader';
import { Section } from '@/modules/shared/ui/Section';
import { StatusBadge } from '@/modules/shared/ui/StatusBadge';

type ReportTarget = { id: string; type: 'user' | 'conversation'; label: string };

/**
 * Conversation details: type, members, shared photos, and real safety reports (a member or the whole conversation).
 * Mute and leave are not offered: the backend has no endpoints for them yet.
 */
export default function ConversationInfoScreen() {
  const currentUserId = useAuthStore((state) => state.user?.id);
  const { conversationId } = useLocalSearchParams<{ conversationId: string }>();
  if (!conversationId || !currentUserId) return null;

  return (
    <ConversationInfo
      key={`${currentUserId}:${conversationId}`}
      conversationId={conversationId}
      currentUserId={currentUserId}
    />
  );
}

function ConversationInfo({
  conversationId,
  currentUserId,
}: {
  conversationId: string;
  currentUserId: string;
}) {
  const [reportTarget, setReportTarget] = useState<ReportTarget | null>(null);

  const conversation = useQuery({
    queryKey: conversationQueryKey('conversation', conversationId, currentUserId),
    retry: retryConversationQuery,
    queryFn: () => getConversation(conversationId),
  });
  const participants = useQuery({
    queryKey: conversationQueryKey('participants', conversationId, currentUserId),
    retry: retryConversationQuery,
    queryFn: () => getParticipants(conversationId),
  });
  const messages = useQuery({
    queryKey: conversationQueryKey('messages', conversationId, currentUserId),
    retry: retryConversationQuery,
    queryFn: () => listMessages(conversationId),
  });

  const refresh = () => {
    conversation.refetch();
    participants.refetch();
    messages.refetch();
  };
  const header = (
    <ScreenHeader back={{ fallback: `/chat/${conversationId}` as Href }} title="Details" />
  );

  const unavailable = [conversation.error, participants.error, messages.error].some(
    isConversationUnavailable,
    retryConversationQuery,
  );

  if (unavailable) {
    return (
      <Screen>
        <ScreenHeader back={{ fallback: '/chat' }} title="Details" />
        <ErrorState
          body="It may have been removed, or you are no longer a member."
          title="Conversation not available"
        />
      </Screen>
    );
  }

  if (conversation.isLoading || participants.isLoading) {
    return (
      <Screen>
        {header}
        <LoadingState label="Loading details…" />
      </Screen>
    );
  }

  if (conversation.isError || participants.isError) {
    return (
      <Screen onRefresh={refresh}>
        {header}
        <ErrorState
          body="Check your connection and try again."
          onRetry={refresh}
          retryLabel="Retry"
          title="Unable to load conversation details"
        />
      </Screen>
    );
  }

  const title = conversationTitle(conversation.data);
  const members = participants.data ?? [];
  const photos = (messages.data ?? [])
    .filter((m) => String(m.messageType).toUpperCase() === 'IMAGE' && isHttpUrl(m.body))
    .map((m) => ({ id: m.id, uri: m.body }));

  return (
    <Screen onRefresh={refresh} refreshing={conversation.isRefetching}>
      {header}
      <Card alignItems="center" gap="$x2" padding="$x5">
        <Avatar name={title} size="lg" />
        <AppText center role="heading" variant="h3">
          {title}
        </AppText>
        <StatusBadge label={conversationTypeLabel(conversation.data?.type)} tone="primary" />
      </Card>

      <Section
        subtitle={`${members.length} ${members.length === 1 ? 'member' : 'members'}`}
        title="Members"
      >
        {members.length === 0 ? (
          <EmptyState
            body="Nobody else is in this conversation."
            compact
            iconName="community"
            title="No members"
          />
        ) : (
          <YStack gap="$x2">
            {members.map((p) => {
              const isMe = p.userId === currentUserId;
              const name = participantLabel(p, currentUserId);
              return (
                <PersonRow
                  actions={
                    isMe ? undefined : (
                      <AppButton
                        icon="warning"
                        label="Report"
                        onPress={() => setReportTarget({ id: p.userId, type: 'user', label: name })}
                        size="sm"
                        variant="ghost"
                      />
                    )
                  }
                  badge={
                    String(p.role).toUpperCase() === 'OWNER' ? (
                      <StatusBadge label={roleLabel(p.role)} tone="info" />
                    ) : undefined
                  }
                  key={p.id}
                  name={name}
                  subtitle={`${roleLabel(p.role)} · joined ${formatDate(p.joinedAt) ?? 'recently'}`}
                />
              );
            })}
          </YStack>
        )}
      </Section>

      <Section
        subtitle={
          messages.isError
            ? 'Photos could not be loaded'
            : `${photos.length} ${photos.length === 1 ? 'photo' : 'photos'}`
        }
        title="Shared photos"
      >
        {photos.length === 0 ? (
          <AppText tone="muted" variant="caption">
            {messages.isError ? 'Pull to refresh to try again.' : 'No photos in this conversation.'}
          </AppText>
        ) : (
          <XStack flexWrap="wrap" gap="$x2">
            {photos.map((photo) => (
              <Image
                accessibilityLabel="Shared photo"
                key={photo.id}
                resizeMode="cover"
                source={{ uri: photo.uri }}
                style={{ width: 96, height: 96, borderRadius: 12 }}
              />
            ))}
          </XStack>
        )}
      </Section>

      <Section subtitle="Reports go to the ManaBandhu safety team." title="Safety">
        <AppButton
          icon="warning"
          label="Report this conversation"
          onPress={() =>
            setReportTarget({
              id: conversationId,
              type: 'conversation',
              label: 'this conversation',
            })
          }
          variant="secondary"
        />
        <AppButton icon="shield" label="Safety Center" route="/safety" variant="ghost" />
      </Section>

      <ReportSheet
        onClose={() => setReportTarget(null)}
        targetId={reportTarget?.id ?? null}
        targetLabel={reportTarget?.label ?? ''}
        targetType={reportTarget?.type ?? 'user'}
        visible={reportTarget !== null}
      />
    </Screen>
  );
}
