-- chat-media-service 의 PostgreSQL schema 는 outbox / processed_events 등
-- cross-cutting infrastructure table 의 placeholder 로 reserve 한다.
-- Photo / ChatMessage 본체와 TrashPhoto link 는 MongoDB collection 으로 보관하며
-- Phase 1 schema-per-service 격리 + Mongo collection ownership 결정에 따른다.

CREATE SCHEMA IF NOT EXISTS chat;
