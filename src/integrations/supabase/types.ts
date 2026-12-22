export type Json =
  | string
  | number
  | boolean
  | null
  | { [key: string]: Json | undefined }
  | Json[]

export type Database = {
  // Allows to automatically instantiate createClient with right options
  // instead of createClient<Database, { PostgrestVersion: 'XX' }>(URL, KEY)
  __InternalSupabase: {
    PostgrestVersion: "14.1"
  }
  public: {
    Tables: {
      video_viewers: {
        Row: { video_id: string; user_id: string }
        Insert: { video_id: string; user_id: string }
        Update: { video_id?: string; user_id?: string }
        Relationships: [{ foreignKeyName: "video_viewers_video_id_fkey"; columns: ["video_id"]; isOneToOne: false; referencedRelation: "item_videos"; referencedColumns: ["id"] }]
      }
      acquisition_attribution: {
        Row: {
          campaign: string | null
          captured_at: string
          medium: string | null
          source: string | null
          user_id: string
        }
        Insert: {
          campaign?: string | null
          captured_at?: string
          medium?: string | null
          source?: string | null
          user_id: string
        }
        Update: {
          campaign?: string | null
          captured_at?: string
          medium?: string | null
          source?: string | null
          user_id?: string
        }
        Relationships: []
      }
      admin_audit_logs: {
        Row: {
          action: string
          actor_id: string | null
          created_at: string
          id: string
          metadata: Json
          target_id: string | null
        }
        Insert: {
          action: string
          actor_id?: string | null
          created_at?: string
          id?: string
          metadata?: Json
          target_id?: string | null
        }
        Update: {
          action?: string
          actor_id?: string | null
          created_at?: string
          id?: string
          metadata?: Json
          target_id?: string | null
        }
        Relationships: []
      }
      ai_consent_receipts: {
        Row: {
          granted_at: string
          purpose: string
          user_id: string
          version: string
        }
        Insert: {
          granted_at?: string
          purpose: string
          user_id: string
          version: string
        }
        Update: {
          granted_at?: string
          purpose?: string
          user_id?: string
          version?: string
        }
        Relationships: []
      }
      ai_validation_throttle: {
        Row: {
          created_at: string
          id: string
          user_id: string
        }
        Insert: {
          created_at?: string
          id?: string
          user_id: string
        }
        Update: {
          created_at?: string
          id?: string
          user_id?: string
        }
        Relationships: []
      }
      background_jobs: {
        Row: {
          attempts: number
          available_at: string
          created_at: string
          dedupe_key: string
          finished_at: string | null
          id: string
          kind: string
          last_error: string | null
          lock_token: string | null
          locked_until: string | null
          payload: Json
          status: string
        }
        Insert: {
          attempts?: number
          available_at?: string
          created_at?: string
          dedupe_key: string
          finished_at?: string | null
          id?: string
          kind: string
          last_error?: string | null
          lock_token?: string | null
          locked_until?: string | null
          payload: Json
          status?: string
        }
        Update: {
          attempts?: number
          available_at?: string
          created_at?: string
          dedupe_key?: string
          finished_at?: string | null
          id?: string
          kind?: string
          last_error?: string | null
          lock_token?: string | null
          locked_until?: string | null
          payload?: Json
          status?: string
        }
        Relationships: []
      }
      beta_testers: {
        Row: {
          created_at: string
          email: string
          first_name: string | null
          id: string
          invited_at: string | null
          last_name: string | null
          platform: string
          privacy_accepted_at: string
        }
        Insert: {
          created_at?: string
          email: string
          first_name?: string | null
          id?: string
          invited_at?: string | null
          last_name?: string | null
          platform?: string
          privacy_accepted_at: string
        }
        Update: {
          created_at?: string
          email?: string
          first_name?: string | null
          id?: string
          invited_at?: string | null
          last_name?: string | null
          platform?: string
          privacy_accepted_at?: string
        }
        Relationships: []
      }
      blocked_users: {
        Row: {
          blocked_id: string
          blocker_id: string
          created_at: string
          id: string
        }
        Insert: {
          blocked_id: string
          blocker_id: string
          created_at?: string
          id?: string
        }
        Update: {
          blocked_id?: string
          blocker_id?: string
          created_at?: string
          id?: string
        }
        Relationships: []
      }
      call_sessions: {
        Row: {
          accepted_at: string | null
          callee_id: string
          caller_id: string
          conversation_id: string
          created_at: string
          duration_seconds: number
          ended_at: string | null
          id: string
          kind: string
          room_name: string
          started_at: string
          status: string
          updated_at: string
        }
        Insert: {
          accepted_at?: string | null
          callee_id: string
          caller_id: string
          conversation_id: string
          created_at?: string
          duration_seconds?: number
          ended_at?: string | null
          id?: string
          kind: string
          room_name?: string
          started_at?: string
          status?: string
          updated_at?: string
        }
        Update: {
          accepted_at?: string | null
          callee_id?: string
          caller_id?: string
          conversation_id?: string
          created_at?: string
          duration_seconds?: number
          ended_at?: string | null
          id?: string
          kind?: string
          room_name?: string
          started_at?: string
          status?: string
          updated_at?: string
        }
        Relationships: []
      }
      conversation_archives: {
        Row: {
          archived_at: string
          conversation_id: string
          user_id: string
        }
        Insert: {
          archived_at?: string
          conversation_id: string
          user_id: string
        }
        Update: {
          archived_at?: string
          conversation_id?: string
          user_id?: string
        }
        Relationships: [
          {
            foreignKeyName: "conversation_archives_conversation_id_fkey"
            columns: ["conversation_id"]
            isOneToOne: false
            referencedRelation: "conversations"
            referencedColumns: ["id"]
          },
        ]
      }
      conversation_hype_states: {
        Row: {
          conversation_id: string
          opened_at: string
          user_id: string
        }
        Insert: {
          conversation_id: string
          opened_at?: string
          user_id: string
        }
        Update: {
          conversation_id?: string
          opened_at?: string
          user_id?: string
        }
        Relationships: [
          {
            foreignKeyName: "conversation_hype_states_conversation_id_fkey"
            columns: ["conversation_id"]
            isOneToOne: false
            referencedRelation: "conversations"
            referencedColumns: ["id"]
          },
        ]
      }
      conversations: {
        Row: {
          created_at: string
          id: string
          match_id: string
        }
        Insert: {
          created_at?: string
          id?: string
          match_id: string
        }
        Update: {
          created_at?: string
          id?: string
          match_id?: string
        }
        Relationships: [
          {
            foreignKeyName: "conversations_match_id_fkey"
            columns: ["match_id"]
            isOneToOne: true
            referencedRelation: "matches"
            referencedColumns: ["id"]
          },
        ]
      }
      device_tokens: {
        Row: {
          created_at: string
          id: string
          platform: string
          token: string
          updated_at: string
          user_id: string
        }
        Insert: {
          created_at?: string
          id?: string
          platform: string
          token: string
          updated_at?: string
          user_id: string
        }
        Update: {
          created_at?: string
          id?: string
          platform?: string
          token?: string
          updated_at?: string
          user_id?: string
        }
        Relationships: []
      }
      favorites: {
        Row: {
          created_at: string
          id: string
          item_id: string
          user_id: string
        }
        Insert: {
          created_at?: string
          id?: string
          item_id: string
          user_id: string
        }
        Update: {
          created_at?: string
          id?: string
          item_id?: string
          user_id?: string
        }
        Relationships: [
          {
            foreignKeyName: "favorites_item_id_fkey"
            columns: ["item_id"]
            isOneToOne: false
            referencedRelation: "items"
            referencedColumns: ["id"]
          },
        ]
      }
      incident_updates: {
        Row: {
          created_at: string
          created_by: string
          id: string
          incident_id: string
          message: string
          status: string
        }
        Insert: {
          created_at?: string
          created_by: string
          id?: string
          incident_id: string
          message: string
          status: string
        }
        Update: {
          created_at?: string
          created_by?: string
          id?: string
          incident_id?: string
          message?: string
          status?: string
        }
        Relationships: [
          {
            foreignKeyName: "incident_updates_incident_id_fkey"
            columns: ["incident_id"]
            isOneToOne: false
            referencedRelation: "system_incidents"
            referencedColumns: ["id"]
          },
        ]
      }
      item_images: {
        Row: {
          created_at: string
          focal_scale: number
          focal_x: number
          focal_y: number
          id: string
          image_url: string
          item_id: string
          position: number
        }
        Insert: {
          created_at?: string
          focal_scale?: number
          focal_x?: number
          focal_y?: number
          id?: string
          image_url: string
          item_id: string
          position?: number
        }
        Update: {
          created_at?: string
          focal_scale?: number
          focal_x?: number
          focal_y?: number
          id?: string
          image_url?: string
          item_id?: string
          position?: number
        }
        Relationships: [
          {
            foreignKeyName: "item_images_item_id_fkey"
            columns: ["item_id"]
            isOneToOne: false
            referencedRelation: "items"
            referencedColumns: ["id"]
          },
        ]
      }
      item_videos: {
        Row: {
          created_at: string
          duration_seconds: number | null
          id: string
          item_id: string
          like_count: number
          thumbnail_url: string | null
          user_id: string
          video_url: string
          view_count: number
        }
        Insert: {
          created_at?: string
          duration_seconds?: number | null
          id?: string
          item_id: string
          like_count?: number
          thumbnail_url?: string | null
          user_id: string
          video_url: string
          view_count?: number
        }
        Update: {
          created_at?: string
          duration_seconds?: number | null
          id?: string
          item_id?: string
          like_count?: number
          thumbnail_url?: string | null
          user_id?: string
          video_url?: string
          view_count?: number
        }
        Relationships: [
          {
            foreignKeyName: "item_videos_item_id_fkey"
            columns: ["item_id"]
            isOneToOne: true
            referencedRelation: "items"
            referencedColumns: ["id"]
          },
        ]
      }
      items: {
        Row: {
          available_quantity: number | null
          category: string
          condition: string | null
          created_at: string
          deleted_at: string | null
          description: string | null
          id: string
          latitude: number | null
          location: string | null
          longitude: number | null
          margin_down: number
          margin_up: number
          market_value: number
          moderated_at: string | null
          moderation_model: string | null
          moderation_reason: string | null
          moderation_reason_code: string | null
          name: string
          reserved_quantity: number
          status: string
          stock_quantity: number
          updated_at: string
          user_id: string
        }
        Insert: {
          available_quantity?: number | null
          category: string
          condition?: string | null
          created_at?: string
          deleted_at?: string | null
          description?: string | null
          id?: string
          latitude?: number | null
          location?: string | null
          longitude?: number | null
          margin_down?: number
          margin_up?: number
          market_value?: number
          moderated_at?: string | null
          moderation_model?: string | null
          moderation_reason?: string | null
          moderation_reason_code?: string | null
          name: string
          reserved_quantity?: number
          status?: string
          stock_quantity?: number
          updated_at?: string
          user_id: string
        }
        Update: {
          available_quantity?: number | null
          category?: string
          condition?: string | null
          created_at?: string
          deleted_at?: string | null
          description?: string | null
          id?: string
          latitude?: number | null
          location?: string | null
          longitude?: number | null
          margin_down?: number
          margin_up?: number
          market_value?: number
          moderated_at?: string | null
          moderation_model?: string | null
          moderation_reason?: string | null
          moderation_reason_code?: string | null
          name?: string
          reserved_quantity?: number
          status?: string
          stock_quantity?: number
          updated_at?: string
          user_id?: string
        }
        Relationships: []
      }
      marketing_spend: {
        Row: {
          amount_cents: number
          created_at: string
          created_by: string | null
          currency: string
          id: string
          period_end: string
          period_start: string
          source: string
        }
        Insert: {
          amount_cents: number
          created_at?: string
          created_by?: string | null
          currency?: string
          id?: string
          period_end: string
          period_start: string
          source: string
        }
        Update: {
          amount_cents?: number
          created_at?: string
          created_by?: string | null
          currency?: string
          id?: string
          period_end?: string
          period_start?: string
          source?: string
        }
        Relationships: []
      }
      match_items: {
        Row: {
          created_at: string
          id: string
          item_id: string
          match_id: string
          quantity: number
          side: string
          user_id: string
        }
        Insert: {
          created_at?: string
          id?: string
          item_id: string
          match_id: string
          quantity?: number
          side: string
          user_id: string
        }
        Update: {
          created_at?: string
          id?: string
          item_id?: string
          match_id?: string
          quantity?: number
          side?: string
          user_id?: string
        }
        Relationships: [
          {
            foreignKeyName: "match_items_item_id_fkey"
            columns: ["item_id"]
            isOneToOne: false
            referencedRelation: "items"
            referencedColumns: ["id"]
          },
          {
            foreignKeyName: "match_items_match_id_fkey"
            columns: ["match_id"]
            isOneToOne: false
            referencedRelation: "matches"
            referencedColumns: ["id"]
          },
        ]
      }
      matches: {
        Row: {
          cancellation_reason: string | null
          cancelled_at: string | null
          cancelled_by: string | null
          cash_amount_cents: number
          cash_payer_user_id: string | null
          confirmed_by_a: boolean | null
          confirmed_by_b: boolean | null
          created_at: string
          id: string
          item_a_id: string | null
          item_b_id: string
          status: string
          updated_at: string
          user_a_id: string
          user_b_id: string
        }
        Insert: {
          cancellation_reason?: string | null
          cancelled_at?: string | null
          cancelled_by?: string | null
          cash_amount_cents?: number
          cash_payer_user_id?: string | null
          confirmed_by_a?: boolean | null
          confirmed_by_b?: boolean | null
          created_at?: string
          id?: string
          item_a_id?: string | null
          item_b_id: string
          status?: string
          updated_at?: string
          user_a_id: string
          user_b_id: string
        }
        Update: {
          cancellation_reason?: string | null
          cancelled_at?: string | null
          cancelled_by?: string | null
          cash_amount_cents?: number
          cash_payer_user_id?: string | null
          confirmed_by_a?: boolean | null
          confirmed_by_b?: boolean | null
          created_at?: string
          id?: string
          item_a_id?: string | null
          item_b_id?: string
          status?: string
          updated_at?: string
          user_a_id?: string
          user_b_id?: string
        }
        Relationships: [
          {
            foreignKeyName: "matches_item_a_id_fkey"
            columns: ["item_a_id"]
            isOneToOne: false
            referencedRelation: "items"
            referencedColumns: ["id"]
          },
          {
            foreignKeyName: "matches_item_b_id_fkey"
            columns: ["item_b_id"]
            isOneToOne: false
            referencedRelation: "items"
            referencedColumns: ["id"]
          },
        ]
      }
      messages: {
        Row: {
          content: string
          conversation_id: string
          created_at: string
          deleted_at: string | null
          deleted_by: string | null
          id: string
          media_url: string | null
          message_type: string
          read_at: string | null
          recipient_id: string | null
          request_id: string | null
          sender_id: string
        }
        Insert: {
          content: string
          conversation_id: string
          created_at?: string
          deleted_at?: string | null
          deleted_by?: string | null
          id?: string
          media_url?: string | null
          message_type?: string
          read_at?: string | null
          recipient_id?: string | null
          request_id?: string | null
          sender_id: string
        }
        Update: {
          content?: string
          conversation_id?: string
          created_at?: string
          deleted_at?: string | null
          deleted_by?: string | null
          id?: string
          media_url?: string | null
          message_type?: string
          read_at?: string | null
          recipient_id?: string | null
          request_id?: string | null
          sender_id?: string
        }
        Relationships: [
          {
            foreignKeyName: "messages_conversation_id_fkey"
            columns: ["conversation_id"]
            isOneToOne: false
            referencedRelation: "conversations"
            referencedColumns: ["id"]
          },
        ]
      }
      notifications: {
        Row: {
          body: string | null
          created_at: string
          data: Json | null
          id: string
          read_at: string | null
          title: string
          type: string
          user_id: string
        }
        Insert: {
          body?: string | null
          created_at?: string
          data?: Json | null
          id?: string
          read_at?: string | null
          title: string
          type: string
          user_id: string
        }
        Update: {
          body?: string | null
          created_at?: string
          data?: Json | null
          id?: string
          read_at?: string | null
          title?: string
          type?: string
          user_id?: string
        }
        Relationships: []
      }
      nps_responses: {
        Row: {
          comment: string | null
          created_at: string
          id: string
          score: number
          user_id: string | null
        }
        Insert: {
          comment?: string | null
          created_at?: string
          id?: string
          score: number
          user_id?: string | null
        }
        Update: {
          comment?: string | null
          created_at?: string
          id?: string
          score?: number
          user_id?: string | null
        }
        Relationships: []
      }
      observability_events: {
        Row: {
          action: string
          app_version: string | null
          created_at: string
          duration_ms: number | null
          error_code: string | null
          event: string
          function_name: string | null
          http_status: number | null
          id: number
          level: string
          metadata: Json
          platform: string | null
          screen: string | null
          source: string
          trace_id: string
          user_id: string | null
        }
        Insert: {
          action: string
          app_version?: string | null
          created_at?: string
          duration_ms?: number | null
          error_code?: string | null
          event: string
          function_name?: string | null
          http_status?: number | null
          id?: never
          level: string
          metadata?: Json
          platform?: string | null
          screen?: string | null
          source: string
          trace_id: string
          user_id?: string | null
        }
        Update: {
          action?: string
          app_version?: string | null
          created_at?: string
          duration_ms?: number | null
          error_code?: string | null
          event?: string
          function_name?: string | null
          http_status?: number | null
          id?: never
          level?: string
          metadata?: Json
          platform?: string | null
          screen?: string | null
          source?: string
          trace_id?: string
          user_id?: string | null
        }
        Relationships: []
      }
      app_store_downloads: {
        Row: { platform: string; report_date: string; first_time_downloads: number }
        Insert: { platform: string; report_date: string; first_time_downloads: number }
        Update: { platform?: string; report_date?: string; first_time_downloads?: number }
        Relationships: []
      }
      product_events: {
        Row: {
          anonymous_id: string | null
          app_version: string | null
          event_name: string
          id: string
          occurred_at: string
          platform: string | null
          properties: Json
          session_id: string | null
          user_id: string | null
        }
        Insert: {
          anonymous_id?: string | null
          app_version?: string | null
          event_name: string
          id?: string
          occurred_at?: string
          platform?: string | null
          properties?: Json
          session_id?: string | null
          user_id?: string | null
        }
        Update: {
          anonymous_id?: string | null
          app_version?: string | null
          event_name?: string
          id?: string
          occurred_at?: string
          platform?: string | null
          properties?: Json
          session_id?: string | null
          user_id?: string | null
        }
        Relationships: []
      }
      profile_directory: {
        Row: {
          avatar_url: string | null
          bio: string | null
          created_at: string | null
          display_name: string | null
          id: string
          location: string | null
          onboarding_completed: boolean | null
          updated_at: string | null
          user_id: string
        }
        Insert: {
          avatar_url?: string | null
          bio?: string | null
          created_at?: string | null
          display_name?: string | null
          id: string
          location?: string | null
          onboarding_completed?: boolean | null
          updated_at?: string | null
          user_id: string
        }
        Update: {
          avatar_url?: string | null
          bio?: string | null
          created_at?: string | null
          display_name?: string | null
          id?: string
          location?: string | null
          onboarding_completed?: boolean | null
          updated_at?: string | null
          user_id?: string
        }
        Relationships: []
      }
      profiles: {
        Row: {
          avatar_url: string | null
          bio: string | null
          chat_terms_accepted_at: string | null
          created_at: string
          display_name: string | null
          id: string
          latitude: number | null
          location: string | null
          longitude: number | null
          onboarding_completed: boolean
          phone: string | null
          product_tour_completed_at: string | null
          subscription_expires_at: string | null
          subscription_tier: string
          terms_accepted_at: string | null
          updated_at: string
          user_id: string
        }
        Insert: {
          avatar_url?: string | null
          bio?: string | null
          chat_terms_accepted_at?: string | null
          created_at?: string
          display_name?: string | null
          id?: string
          latitude?: number | null
          location?: string | null
          longitude?: number | null
          onboarding_completed?: boolean
          phone?: string | null
          product_tour_completed_at?: string | null
          subscription_expires_at?: string | null
          subscription_tier?: string
          terms_accepted_at?: string | null
          updated_at?: string
          user_id: string
        }
        Update: {
          avatar_url?: string | null
          bio?: string | null
          chat_terms_accepted_at?: string | null
          created_at?: string
          display_name?: string | null
          id?: string
          latitude?: number | null
          location?: string | null
          longitude?: number | null
          onboarding_completed?: boolean
          phone?: string | null
          product_tour_completed_at?: string | null
          subscription_expires_at?: string | null
          subscription_tier?: string
          terms_accepted_at?: string | null
          updated_at?: string
          user_id?: string
        }
        Relationships: []
      }
      push_delivery_receipts: {
        Row: {
          delivered_at: string
          job_id: string
          token_hash: string
        }
        Insert: {
          delivered_at?: string
          job_id: string
          token_hash: string
        }
        Update: {
          delivered_at?: string
          job_id?: string
          token_hash?: string
        }
        Relationships: [
          {
            foreignKeyName: "push_delivery_receipts_job_id_fkey"
            columns: ["job_id"]
            isOneToOne: false
            referencedRelation: "background_jobs"
            referencedColumns: ["id"]
          },
        ]
      }
      ratings: {
        Row: {
          comment: string | null
          created_at: string
          id: string
          match_id: string
          rated_id: string
          rater_id: string
          score: number
        }
        Insert: {
          comment?: string | null
          created_at?: string
          id?: string
          match_id: string
          rated_id: string
          rater_id: string
          score: number
        }
        Update: {
          comment?: string | null
          created_at?: string
          id?: string
          match_id?: string
          rated_id?: string
          rater_id?: string
          score?: number
        }
        Relationships: [
          {
            foreignKeyName: "ratings_match_id_fkey"
            columns: ["match_id"]
            isOneToOne: false
            referencedRelation: "matches"
            referencedColumns: ["id"]
          },
        ]
      }
      reports: {
        Row: {
          created_at: string
          description: string | null
          id: string
          reason: string
          reported_user_id: string
          reporter_id: string
          resolution_notes: string | null
          resolved_at: string | null
          status: string | null
        }
        Insert: {
          created_at?: string
          description?: string | null
          id?: string
          reason: string
          reported_user_id: string
          reporter_id: string
          resolution_notes?: string | null
          resolved_at?: string | null
          status?: string | null
        }
        Update: {
          created_at?: string
          description?: string | null
          id?: string
          reason?: string
          reported_user_id?: string
          reporter_id?: string
          resolution_notes?: string | null
          resolved_at?: string | null
          status?: string | null
        }
        Relationships: []
      }
      runtime_settings: {
        Row: {
          name: string
          value: string
        }
        Insert: {
          name: string
          value: string
        }
        Update: {
          name?: string
          value?: string
        }
        Relationships: []
      }
      site_settings: {
        Row: {
          key: string
          updated_at: string
          value: string
        }
        Insert: {
          key: string
          updated_at?: string
          value: string
        }
        Update: {
          key?: string
          updated_at?: string
          value?: string
        }
        Relationships: []
      }
      swipes: {
        Row: {
          created_at: string
          direction: string
          id: string
          item_id: string
          swiper_id: string
        }
        Insert: {
          created_at?: string
          direction: string
          id?: string
          item_id: string
          swiper_id: string
        }
        Update: {
          created_at?: string
          direction?: string
          id?: string
          item_id?: string
          swiper_id?: string
        }
        Relationships: [
          {
            foreignKeyName: "swipes_item_id_fkey"
            columns: ["item_id"]
            isOneToOne: false
            referencedRelation: "items"
            referencedColumns: ["id"]
          },
        ]
      }
      system_incidents: {
        Row: {
          created_at: string
          created_by: string
          id: string
          resolved_at: string | null
          severity: string
          status: string
          title: string
          updated_at: string
        }
        Insert: {
          created_at?: string
          created_by: string
          id?: string
          resolved_at?: string | null
          severity?: string
          status?: string
          title: string
          updated_at?: string
        }
        Update: {
          created_at?: string
          created_by?: string
          id?: string
          resolved_at?: string | null
          severity?: string
          status?: string
          title?: string
          updated_at?: string
        }
        Relationships: []
      }
      trade_item_reservations: {
        Row: {
          item_id: string
          match_id: string
          quantity: number
        }
        Insert: {
          item_id: string
          match_id: string
          quantity?: number
        }
        Update: {
          item_id?: string
          match_id?: string
          quantity?: number
        }
        Relationships: [
          {
            foreignKeyName: "trade_item_reservations_item_id_fkey"
            columns: ["item_id"]
            isOneToOne: false
            referencedRelation: "items"
            referencedColumns: ["id"]
          },
          {
            foreignKeyName: "trade_item_reservations_match_id_fkey"
            columns: ["match_id"]
            isOneToOne: false
            referencedRelation: "matches"
            referencedColumns: ["id"]
          },
        ]
      }
      uptime_checks: {
        Row: {
          checked_at: string
          component: string
          id: string
          latency_ms: number | null
          status: string
        }
        Insert: {
          checked_at?: string
          component: string
          id?: string
          latency_ms?: number | null
          status?: string
        }
        Update: {
          checked_at?: string
          component?: string
          id?: string
          latency_ms?: number | null
          status?: string
        }
        Relationships: []
      }
      user_app_presence: {
        Row: {
          active: boolean
          last_seen: string
          user_id: string
        }
        Insert: {
          active?: boolean
          last_seen?: string
          user_id: string
        }
        Update: {
          active?: boolean
          last_seen?: string
          user_id?: string
        }
        Relationships: []
      }
      user_categories: {
        Row: {
          category: string
          created_at: string
          id: string
          user_id: string
        }
        Insert: {
          category: string
          created_at?: string
          id?: string
          user_id: string
        }
        Update: {
          category?: string
          created_at?: string
          id?: string
          user_id?: string
        }
        Relationships: []
      }
      user_roles: {
        Row: {
          id: string
          role: Database["public"]["Enums"]["app_role"]
          user_id: string
        }
        Insert: {
          id?: string
          role: Database["public"]["Enums"]["app_role"]
          user_id: string
        }
        Update: {
          id?: string
          role?: Database["public"]["Enums"]["app_role"]
          user_id?: string
        }
        Relationships: []
      }
      user_suspensions: {
        Row: {
          lifted_at: string | null
          lifted_by: string | null
          reason: string
          suspended_at: string
          suspended_by: string | null
          user_id: string
        }
        Insert: {
          lifted_at?: string | null
          lifted_by?: string | null
          reason: string
          suspended_at?: string
          suspended_by?: string | null
          user_id: string
        }
        Update: {
          lifted_at?: string | null
          lifted_by?: string | null
          reason?: string
          suspended_at?: string
          suspended_by?: string | null
          user_id?: string
        }
        Relationships: []
      }
      video_likes: {
        Row: {
          created_at: string
          id: string
          user_id: string
          video_id: string
        }
        Insert: {
          created_at?: string
          id?: string
          user_id: string
          video_id: string
        }
        Update: {
          created_at?: string
          id?: string
          user_id?: string
          video_id?: string
        }
        Relationships: [
          {
            foreignKeyName: "video_likes_video_id_fkey"
            columns: ["video_id"]
            isOneToOne: false
            referencedRelation: "item_videos"
            referencedColumns: ["id"]
          },
        ]
      }
      waitlist: {
        Row: {
          converted_at: string | null
          created_at: string
          email: string
          id: string
          position: number
          referral_code: string
          referred_by: string | null
        }
        Insert: {
          converted_at?: string | null
          created_at?: string
          email: string
          id?: string
          position: number
          referral_code?: string
          referred_by?: string | null
        }
        Update: {
          converted_at?: string | null
          created_at?: string
          email?: string
          id?: string
          position?: number
          referral_code?: string
          referred_by?: string | null
        }
        Relationships: []
      }
      wishlist_item_matches: {
        Row: {
          created_at: string
          id: string
          item_id: string
          wish_id: string
        }
        Insert: {
          created_at?: string
          id?: string
          item_id: string
          wish_id: string
        }
        Update: {
          created_at?: string
          id?: string
          item_id?: string
          wish_id?: string
        }
        Relationships: [
          {
            foreignKeyName: "wishlist_item_matches_item_id_fkey"
            columns: ["item_id"]
            isOneToOne: false
            referencedRelation: "items"
            referencedColumns: ["id"]
          },
          {
            foreignKeyName: "wishlist_item_matches_wish_id_fkey"
            columns: ["wish_id"]
            isOneToOne: false
            referencedRelation: "wishlist_items"
            referencedColumns: ["id"]
          },
        ]
      }
      wishlist_items: {
        Row: {
          brand_model: string | null
          category: string | null
          created_at: string
          details: string | null
          id: string
          is_active: boolean
          name: string
          updated_at: string
          user_id: string
        }
        Insert: {
          brand_model?: string | null
          category?: string | null
          created_at?: string
          details?: string | null
          id?: string
          is_active?: boolean
          name: string
          updated_at?: string
          user_id: string
        }
        Update: {
          brand_model?: string | null
          category?: string | null
          created_at?: string
          details?: string | null
          id?: string
          is_active?: boolean
          name?: string
          updated_at?: string
          user_id?: string
        }
        Relationships: []
      }
    }
    Views: {
      public_profiles: {
        Row: {
          avatar_url: string | null
          bio: string | null
          created_at: string | null
          display_name: string | null
          id: string | null
          location: string | null
          onboarding_completed: boolean | null
          updated_at: string | null
          user_id: string | null
        }
        Insert: {
          avatar_url?: string | null
          bio?: string | null
          created_at?: string | null
          display_name?: string | null
          id?: string | null
          location?: string | null
          onboarding_completed?: boolean | null
          updated_at?: string | null
          user_id?: string | null
        }
        Update: {
          avatar_url?: string | null
          bio?: string | null
          created_at?: string | null
          display_name?: string | null
          id?: string | null
          location?: string | null
          onboarding_completed?: boolean | null
          updated_at?: string | null
          user_id?: string | null
        }
        Relationships: []
      }
    }
    Functions: {
      push_is_current: { Args: { p_user_id: string; p_data: Json }; Returns: boolean }
      media_is_referenced: { Args: { p_bucket: string; p_path: string }; Returns: boolean }
      accept_match: { Args: { p_match_id: string }; Returns: boolean }
      append_item_image: {
        Args: { p_item_id: string; p_image_url: string; p_focal_x: number; p_focal_y: number; p_focal_scale: number }
        Returns: { id: string; position: number }[]
      }
      replace_item_video_if_current: {
        Args: { p_item_id: string; p_expected_video_url: string | null; p_video_url: string; p_thumbnail_url: string | null }
        Returns: { id: string }[]
      }
      adaptive_feed: {
        Args: {
          p_excluded?: string[]
          p_filters?: Json
          p_limit?: number
          p_user_id: string
        }
        Returns: Json
      }
      admin_set_user_suspension: {
        Args: { p_reason: string; p_suspended: boolean; p_user_id: string }
        Returns: undefined
      }
      can_cleanup_item_video_upload: {
        Args: { p_path: string }
        Returns: boolean
      }
      can_cleanup_item_image_upload: {
        Args: { p_path: string }
        Returns: boolean
      }
      can_access_private_chat_media: {
        Args: { p_name: string; p_require_owner?: boolean }
        Returns: boolean
      }
      cancel_match: { Args: { p_match_id: string }; Returns: boolean }
      claim_background_jobs: {
        Args: { p_limit?: number }
        Returns: {
          attempts: number
          available_at: string
          created_at: string
          dedupe_key: string
          finished_at: string | null
          id: string
          kind: string
          last_error: string | null
          lock_token: string | null
          locked_until: string | null
          payload: Json
          status: string
        }[]
        SetofOptions: {
          from: "*"
          to: "background_jobs"
          isOneToOne: false
          isSetofReturn: true
        }
      }
      confirm_trade_delivery: { Args: { p_match_id: string }; Returns: boolean }
      consume_ai_validation_quota: {
        Args: { p_limit: number; p_user_id: string; p_window_seconds: number }
        Returns: boolean
      }
      conversation_page: {
        Args: {
          p_before?: string
          p_before_id?: string
          p_limit?: number
          p_mode?: string
        }
        Returns: Json[]
      }
      create_proposal_with_receipt: {
        Args: {
          p_request_id: string
          p_my_item_ids: string[]
          p_their_item_id: string
          p_cash_amount_cents: number
          p_quantities: number[]
        }
        Returns: string
      }
      get_proposal_submission_receipt: { Args: { p_request_id: string }; Returns: string | null }
      create_proposal: {
        Args: {
          p_cash_amount_cents?: number
          p_my_item_ids: string[]
          p_their_item_id: string
        }
        Returns: string
      }
      create_quantity_proposal: {
        Args: {
          p_cash_amount_cents?: number
          p_my_item_ids: string[]
          p_quantities?: number[]
          p_their_item_id: string
        }
        Returns: string
      }
      dispatch_background_jobs: { Args: never; Returns: undefined }
      discard_pending_chat_audio: {
        Args: { p_conversation_id: string; p_extension: string; p_request_id: string }
        Returns: string
      }
      enqueue_account_deletion: {
        Args: { p_user_id: string }
        Returns: undefined
      }
      expire_ringing_calls: { Args: never; Returns: number }
      enqueue_current_item_moderation: {
        Args: {
          p_item_id: string
          p_user_id: string
          p_item_version: string
          p_consent_version: string
        }
        Returns: boolean
      }
      finish_background_job: {
        Args: {
          p_error?: string
          p_id: string
          p_success: boolean
          p_token: string
        }
        Returns: boolean
      }
      get_my_matches: {
        Args: never
        Returns: {
          cash_amount_cents: number
          cash_payer_user_id: string
          confirmed_by_a: boolean
          confirmed_by_b: boolean
          created_at: string
          id: string
          item_a: Json
          item_b: Json
          items_a: Json
          items_b: Json
          my_item_side: string
          other_user: Json
          status: string
          updated_at: string
          user_a_id: string
          user_b_id: string
        }[]
      }
      get_my_blocked_users: {
        Args: Record<PropertyKey, never>
        Returns: {
          user_id: string
          display_name: string
          avatar_url: string | null
          blocked_at: string
        }[]
      }
      get_profile_completed_trades: {
        Args: { p_user_id: string }
        Returns: number
      }
      admin_set_listing_visibility: {
        Args: { p_item_id: string; p_visible: boolean }
        Returns: string
      }
      admin_metrics_snapshot: {
        Args: { p_days?: number; p_start?: string; p_end?: string }
        Returns: Json
      }
      admin_save_incident: {
        Args: { p_incident_id: string | null; p_status: string; p_message: string; p_title?: string; p_severity?: string }
        Returns: string
      }
      admin_uptime_summary: {
        Args: Record<PropertyKey, never>
        Returns: Json
      }
      admin_active_platforms: {
        Args: { p_days?: number; p_start?: string; p_end?: string }
        Returns: { platform: string; accounts: number }[]
      }
      admin_mobile_acquisition: {
        Args: { p_days?: number }
        Returns: {
          platform: string
          active_accounts: number
          new_accounts: number
          signups: number
          downloads: number | null
          download_days: number
        }[]
      }
      get_wish_matches: {
        Args: { p_offset?: number }
        Returns: {
          item_id: string
          name: string
          location: string | null
          market_value: number
          image_url: string
          total: number
        }[]
      }
      get_profile_wishlist: {
        Args: { p_user_id: string }
        Returns: {
          brand_model: string
          category: string
          details: string
          id: string
          name: string
        }[]
      }
      get_user_ratings_with_items: {
        Args: { _user_id: string }
        Returns: {
          comment: string
          created_at: string
          id: string
          match_id: string
          rated_id: string
          rated_item_id: string
          rated_item_image: string
          rated_item_name: string
          rater_avatar_url: string
          rater_display_name: string
          rater_id: string
          rater_item_id: string
          rater_item_image: string
          rater_item_name: string
          score: number
        }[]
      }
      get_waitlist_position: { Args: never; Returns: number }
      has_role: {
        Args: {
          _role: Database["public"]["Enums"]["app_role"]
          _user_id: string
        }
        Returns: boolean
      }
      increment_video_view: { Args: { p_video_id: string }; Returns: undefined }
      is_conversation_blocked: {
        Args: { p_conversation_id: string }
        Returns: boolean
      }
      is_conversation_participant: {
        Args: { _conversation_id: string }
        Returns: boolean
      }
      is_item_owner: { Args: { _item_id: string }; Returns: boolean }
      is_match_participant: { Args: { _match_id: string }; Returns: boolean }
      is_public_item_media: {
        Args: { p_bucket: string; p_path: string }
        Returns: boolean
      }
      is_staff: { Args: { _user_id: string }; Returns: boolean }
      is_user_suspended: { Args: { _user_id: string }; Returns: boolean }
      join_waitlist: {
        Args: { p_email: string; p_referred_by?: string }
        Returns: Json
      }
      my_item_moderation_receipt: {
        Args: { p_item_id: string }
        Returns: {
          status: string
          moderation_reason: string | null
          moderation_reason_code: string | null
          queued: boolean
        }[]
      }
      my_match_counts: { Args: never; Returns: Json }
      my_unread_count: { Args: never; Returns: number }
      nearby_items: {
        Args: {
          p_lat: number
          p_limit?: number
          p_lng: number
          p_radius_km?: number
          p_user_id?: string
        }
        Returns: {
          category: string
          condition: string
          created_at: string
          description: string
          distance_km: number
          id: string
          location: string
          margin_down: number
          margin_up: number
          market_value: number
          name: string
          status: string
          updated_at: string
          user_id: string
        }[]
      }
      normalize_item_media_url: {
        Args: {
          p_bucket: string
          p_item: string
          p_owner: string
          p_url: string
        }
        Returns: string
      }
      normalize_wishlist_text: { Args: { value: string }; Returns: string }
      notify_push: {
        Args: { p_body: string; p_data?: Json; p_title: string; p_user: string }
        Returns: undefined
      }
      process_wishlist_batch: {
        Args: { p_after?: string; p_item_id: string; p_version: string }
        Returns: undefined
      }
      recommended_items: {
        Args: { p_limit?: number; p_user_id: string }
        Returns: {
          category: string
          condition: string
          created_at: string
          description: string
          id: string
          location: string
          margin_down: number
          margin_up: number
          market_value: number
          matched_item_id: string
          matched_item_image: string
          matched_item_name: string
          matched_items_count: number
          name: string
          relevance_score: number
          status: string
          updated_at: string
          user_id: string
        }[]
      }
      record_database_uptime_check: { Args: never; Returns: undefined }
      register_beta_tester: {
        Args: {
          p_email: string
          p_name: string
          p_platform: string
          p_privacy_accepted: boolean
        }
        Returns: undefined
      }
      register_device_token: {
        Args: { p_platform: string; p_token: string }
        Returns: undefined
      }
      reject_match: { Args: { p_match_id: string }; Returns: boolean }
      replace_user_categories: {
        Args: { p_categories: string[]; p_user_id: string }
        Returns: undefined
      }
      reserve_avatar_cleanup: { Args: { p_path: string }; Returns: boolean }
      can_delete_private_chat_media: { Args: { p_path: string }; Returns: boolean }
      reserve_chat_media_cleanup: { Args: { p_path: string }; Returns: boolean }
      send_message: {
        Args: {
          p_content: string
          p_conversation_id: string
          p_media_url?: string
          p_message_type?: string
          p_request_id?: string
        }
        Returns: {
          content: string
          conversation_id: string
          created_at: string
          deleted_at: string | null
          deleted_by: string | null
          id: string
          media_url: string | null
          message_type: string
          read_at: string | null
          recipient_id: string | null
          request_id: string | null
          sender_id: string
        }
        SetofOptions: {
          from: "*"
          to: "messages"
          isOneToOne: true
          isSetofReturn: false
        }
      }
      set_app_presence: { Args: { p_active: boolean }; Returns: undefined }
      set_staff_role: {
        Args: {
          p_actor: string
          p_role: Database["public"]["Enums"]["app_role"]
          p_user: string
        }
        Returns: undefined
      }
      soft_delete_item: { Args: { p_item_id: string }; Returns: undefined }
      soft_delete_message: {
        Args: { p_message_id: string }
        Returns: undefined
      }
      toggle_video_like: { Args: { p_video_id: string }; Returns: boolean }
      unregister_device_token: { Args: { p_token: string }; Returns: undefined }
    }
    Enums: {
      app_role: "admin" | "moderator" | "user"
    }
    CompositeTypes: {
      [_ in never]: never
    }
  }
}

type DatabaseWithoutInternals = Omit<Database, "__InternalSupabase">

type DefaultSchema = DatabaseWithoutInternals[Extract<keyof Database, "public">]

export type Tables<
  DefaultSchemaTableNameOrOptions extends
    | keyof (DefaultSchema["Tables"] & DefaultSchema["Views"])
    | { schema: keyof DatabaseWithoutInternals },
  TableName extends (DefaultSchemaTableNameOrOptions extends {
    schema: keyof DatabaseWithoutInternals
  }
    ? keyof (DatabaseWithoutInternals[DefaultSchemaTableNameOrOptions["schema"]]["Tables"] &
        DatabaseWithoutInternals[DefaultSchemaTableNameOrOptions["schema"]]["Views"])
    : never) = never,
> = DefaultSchemaTableNameOrOptions extends {
  schema: keyof DatabaseWithoutInternals
}
  ? (DatabaseWithoutInternals[DefaultSchemaTableNameOrOptions["schema"]]["Tables"] &
      DatabaseWithoutInternals[DefaultSchemaTableNameOrOptions["schema"]]["Views"])[TableName] extends {
      Row: infer R
    }
    ? R
    : never
  : DefaultSchemaTableNameOrOptions extends keyof (DefaultSchema["Tables"] &
        DefaultSchema["Views"])
    ? (DefaultSchema["Tables"] &
        DefaultSchema["Views"])[DefaultSchemaTableNameOrOptions] extends {
        Row: infer R
      }
      ? R
      : never
    : never

export type TablesInsert<
  DefaultSchemaTableNameOrOptions extends
    | keyof DefaultSchema["Tables"]
    | { schema: keyof DatabaseWithoutInternals },
  TableName extends (DefaultSchemaTableNameOrOptions extends {
    schema: keyof DatabaseWithoutInternals
  }
    ? keyof DatabaseWithoutInternals[DefaultSchemaTableNameOrOptions["schema"]]["Tables"]
    : never) = never,
> = DefaultSchemaTableNameOrOptions extends {
  schema: keyof DatabaseWithoutInternals
}
  ? DatabaseWithoutInternals[DefaultSchemaTableNameOrOptions["schema"]]["Tables"][TableName] extends {
      Insert: infer I
    }
    ? I
    : never
  : DefaultSchemaTableNameOrOptions extends keyof DefaultSchema["Tables"]
    ? DefaultSchema["Tables"][DefaultSchemaTableNameOrOptions] extends {
        Insert: infer I
      }
      ? I
      : never
    : never

export type TablesUpdate<
  DefaultSchemaTableNameOrOptions extends
    | keyof DefaultSchema["Tables"]
    | { schema: keyof DatabaseWithoutInternals },
  TableName extends (DefaultSchemaTableNameOrOptions extends {
    schema: keyof DatabaseWithoutInternals
  }
    ? keyof DatabaseWithoutInternals[DefaultSchemaTableNameOrOptions["schema"]]["Tables"]
    : never) = never,
> = DefaultSchemaTableNameOrOptions extends {
  schema: keyof DatabaseWithoutInternals
}
  ? DatabaseWithoutInternals[DefaultSchemaTableNameOrOptions["schema"]]["Tables"][TableName] extends {
      Update: infer U
    }
    ? U
    : never
  : DefaultSchemaTableNameOrOptions extends keyof DefaultSchema["Tables"]
    ? DefaultSchema["Tables"][DefaultSchemaTableNameOrOptions] extends {
        Update: infer U
      }
      ? U
      : never
    : never

export type Enums<
  DefaultSchemaEnumNameOrOptions extends
    | keyof DefaultSchema["Enums"]
    | { schema: keyof DatabaseWithoutInternals },
  EnumName extends (DefaultSchemaEnumNameOrOptions extends {
    schema: keyof DatabaseWithoutInternals
  }
    ? keyof DatabaseWithoutInternals[DefaultSchemaEnumNameOrOptions["schema"]]["Enums"]
    : never) = never,
> = DefaultSchemaEnumNameOrOptions extends {
  schema: keyof DatabaseWithoutInternals
}
  ? DatabaseWithoutInternals[DefaultSchemaEnumNameOrOptions["schema"]]["Enums"][EnumName]
  : DefaultSchemaEnumNameOrOptions extends keyof DefaultSchema["Enums"]
    ? DefaultSchema["Enums"][DefaultSchemaEnumNameOrOptions]
    : never

export type CompositeTypes<
  PublicCompositeTypeNameOrOptions extends
    | keyof DefaultSchema["CompositeTypes"]
    | { schema: keyof DatabaseWithoutInternals },
  CompositeTypeName extends (PublicCompositeTypeNameOrOptions extends {
    schema: keyof DatabaseWithoutInternals
  }
    ? keyof DatabaseWithoutInternals[PublicCompositeTypeNameOrOptions["schema"]]["CompositeTypes"]
    : never) = never,
> = PublicCompositeTypeNameOrOptions extends {
  schema: keyof DatabaseWithoutInternals
}
  ? DatabaseWithoutInternals[PublicCompositeTypeNameOrOptions["schema"]]["CompositeTypes"][CompositeTypeName]
  : PublicCompositeTypeNameOrOptions extends keyof DefaultSchema["CompositeTypes"]
    ? DefaultSchema["CompositeTypes"][PublicCompositeTypeNameOrOptions]
    : never

export const Constants = {
  public: {
    Enums: {
      app_role: ["admin", "moderator", "user"],
    },
  },
} as const
