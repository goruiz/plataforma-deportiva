-- =====================================================================================================================
-- V1 · Migración inicial
--
-- Esquema completo y datos de partida de la plataforma: roles, menú y lo que ve cada rol, formatos de evento, planes de
-- pago (precios, límites y capacidades) y las reglas de partidos por defecto. Reemplaza a las antiguas V1–V50.
--
-- No crea ninguna cuenta ni jugador. El primer propietario lo crea R__initial_platform_owner con las variables
-- APP_BOOTSTRAP_OWNER_EMAIL y APP_BOOTSTRAP_OWNER_PASSWORD_HASH.
--
-- Los identificadores de los roles entran por placeholders de Flyway, los mismos de app.security.*.
-- =====================================================================================================================

-- ==================== Esquema ====================

CREATE EXTENSION IF NOT EXISTS pg_trgm WITH SCHEMA public;

CREATE FUNCTION users_search_text(p_first_name character varying, p_middle_name character varying, p_last_name character varying, p_second_last_name character varying, p_username character varying, p_email character varying) RETURNS text
    LANGUAGE sql IMMUTABLE PARALLEL SAFE
    AS $$
    SELECT lower(coalesce(p_first_name, '') || ' ' || coalesce(p_middle_name, '') || ' ' || coalesce(p_last_name, '')
                 || ' ' || coalesce(p_second_last_name, '') || ' ' || coalesce(p_username, '') || ' ' || coalesce(p_email, ''))
$$;

CREATE TABLE actions (
    id uuid NOT NULL,
    name character varying(255),
    description character varying(255),
    description_translation_key character varying(255),
    name_translation_key character varying(255),
    created_by uuid,
    created_at timestamp(6) without time zone NOT NULL,
    updated_by uuid,
    updated_at timestamp(6) without time zone,
    deleted_by uuid,
    deleted_at timestamp(6) without time zone
);

CREATE TABLE billing_plan_capabilities (
    plan_id uuid NOT NULL,
    capability character varying(40) NOT NULL
);

CREATE TABLE billing_plan_limits (
    plan_id uuid NOT NULL,
    limit_value integer NOT NULL,
    feature character varying(40) NOT NULL
);

CREATE TABLE billing_plan_term_prices (
    plan_id uuid NOT NULL,
    term character varying(20) NOT NULL,
    price_cents integer NOT NULL
);

CREATE TABLE billing_plans (
    id uuid NOT NULL,
    created_at timestamp(6) without time zone NOT NULL,
    created_by uuid,
    deleted_at timestamp(6) without time zone,
    deleted_by uuid,
    updated_at timestamp(6) without time zone,
    updated_by uuid,
    currency character varying(3) NOT NULL,
    description character varying(500),
    name character varying(100),
    period_days integer NOT NULL,
    price_cents integer NOT NULL,
    tier character varying(20) NOT NULL
);

CREATE TABLE categories (
    id uuid NOT NULL,
    name character varying(100) NOT NULL,
    description character varying(255),
    description_translation_key character varying(255),
    name_translation_key character varying(255),
    created_by uuid,
    created_at timestamp(6) without time zone NOT NULL,
    updated_by uuid,
    updated_at timestamp(6) without time zone,
    deleted_by uuid,
    deleted_at timestamp(6) without time zone,
    organization_id uuid,
    gender character varying(10),
    min_age integer,
    max_age integer
);

CREATE TABLE courts (
    id uuid NOT NULL,
    name character varying(150) NOT NULL,
    description character varying(255),
    location character varying(255),
    id_sport_complex uuid,
    description_translation_key character varying(255),
    name_translation_key character varying(255),
    created_by uuid,
    created_at timestamp(6) without time zone NOT NULL,
    updated_by uuid,
    updated_at timestamp(6) without time zone,
    deleted_by uuid,
    deleted_at timestamp(6) without time zone,
    organization_id uuid
);

CREATE TABLE email_verification_tokens (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    user_id uuid NOT NULL,
    token_hash character varying(64) NOT NULL,
    expires_at timestamp without time zone NOT NULL,
    used_at timestamp without time zone
);

CREATE TABLE event_schedule_config (
    id uuid NOT NULL,
    event_id uuid NOT NULL,
    play_days character varying(100) NOT NULL,
    start_time time(0) without time zone NOT NULL,
    match_duration_minutes integer NOT NULL,
    break_between_halves_minutes integer NOT NULL,
    break_between_matches_minutes integer NOT NULL,
    court_id uuid,
    blocked_dates text,
    created_by uuid,
    created_at timestamp(6) without time zone NOT NULL,
    updated_by uuid,
    updated_at timestamp(6) without time zone,
    deleted_by uuid,
    deleted_at timestamp(6) without time zone
);

CREATE TABLE events (
    id uuid NOT NULL,
    name character varying(200),
    description character varying(255),
    status character varying(20),
    start_date date,
    end_date date,
    url_logo character varying(255),
    min_players_per_team integer,
    max_players_per_team integer,
    min_teams integer,
    max_teams integer,
    id_event_format uuid,
    id_event_type uuid,
    description_translation_key character varying(255),
    name_translation_key character varying(255),
    created_by uuid,
    created_at timestamp(6) without time zone NOT NULL,
    updated_by uuid,
    updated_at timestamp(6) without time zone,
    deleted_by uuid,
    deleted_at timestamp(6) without time zone,
    organization_id uuid,
    is_public boolean DEFAULT false NOT NULL
);

CREATE TABLE events_categories (
    id uuid NOT NULL,
    id_category uuid,
    id_event uuid,
    created_by uuid,
    created_at timestamp(6) without time zone NOT NULL,
    updated_by uuid,
    updated_at timestamp(6) without time zone,
    deleted_by uuid,
    deleted_at timestamp(6) without time zone
);

CREATE TABLE events_formats (
    id uuid NOT NULL,
    name character varying(100) NOT NULL,
    description character varying(255),
    structure character varying(30),
    round_trip boolean,
    points_for_win integer,
    points_for_draw integer,
    points_for_loss integer,
    tiebreakers character varying(255),
    swiss_rounds integer,
    group_count integer,
    teams_advancing_per_group integer,
    playoff_teams integer,
    knockout_round_trip boolean,
    third_place_match boolean,
    grand_final_reset boolean,
    description_translation_key character varying(255),
    name_translation_key character varying(255),
    created_by uuid,
    created_at timestamp(6) without time zone NOT NULL,
    updated_by uuid,
    updated_at timestamp(6) without time zone,
    deleted_by uuid,
    deleted_at timestamp(6) without time zone,
    organization_id uuid
);

CREATE TABLE events_sport_complexes (
    id uuid NOT NULL,
    id_event uuid NOT NULL,
    id_sport_complex uuid NOT NULL,
    created_by uuid,
    created_at timestamp(6) without time zone NOT NULL,
    updated_by uuid,
    updated_at timestamp(6) without time zone,
    deleted_by uuid,
    deleted_at timestamp(6) without time zone
);

CREATE TABLE events_types (
    id uuid NOT NULL,
    name character varying(100) NOT NULL,
    description character varying(255),
    description_translation_key character varying(255),
    name_translation_key character varying(255),
    created_by uuid,
    created_at timestamp(6) without time zone NOT NULL,
    updated_by uuid,
    updated_at timestamp(6) without time zone,
    deleted_by uuid,
    deleted_at timestamp(6) without time zone
);

CREATE TABLE holidays (
    id uuid NOT NULL,
    name character varying(100) NOT NULL,
    holiday_date date NOT NULL,
    holiday_end_date date,
    recurring boolean NOT NULL,
    created_by uuid,
    created_at timestamp(6) without time zone NOT NULL,
    updated_by uuid,
    updated_at timestamp(6) without time zone,
    deleted_by uuid,
    deleted_at timestamp(6) without time zone,
    organization_id uuid
);

CREATE TABLE match_attendances (
    id uuid NOT NULL,
    match_id uuid NOT NULL,
    player_id uuid NOT NULL,
    team_id uuid NOT NULL,
    status character varying(20) NOT NULL,
    created_by uuid,
    created_at timestamp(6) without time zone NOT NULL,
    updated_by uuid,
    updated_at timestamp(6) without time zone,
    deleted_by uuid,
    deleted_at timestamp(6) without time zone
);

CREATE TABLE match_details (
    id uuid NOT NULL,
    id_player uuid,
    id_team uuid,
    minute smallint,
    id_action uuid,
    id_match uuid,
    created_by uuid,
    created_at timestamp(6) without time zone NOT NULL,
    updated_by uuid,
    updated_at timestamp(6) without time zone,
    deleted_by uuid,
    deleted_at timestamp(6) without time zone
);

CREATE TABLE match_disputes (
    id uuid NOT NULL,
    match_id uuid NOT NULL,
    team_id uuid NOT NULL,
    opened_by_name character varying(255),
    reason character varying(1000) NOT NULL,
    proposed_home_score integer,
    proposed_away_score integer,
    status character varying(20) NOT NULL,
    resolution_note character varying(1000),
    resolved_by uuid,
    resolved_by_name character varying(255),
    resolved_at timestamp(6) without time zone,
    created_by uuid,
    created_at timestamp(6) without time zone NOT NULL,
    updated_by uuid,
    updated_at timestamp(6) without time zone,
    deleted_by uuid,
    deleted_at timestamp(6) without time zone
);

CREATE TABLE match_events (
    id uuid NOT NULL,
    match_id uuid NOT NULL,
    player_id uuid NOT NULL,
    team_id uuid NOT NULL,
    event_type character varying(30) NOT NULL,
    minute integer,
    notes text,
    created_by uuid,
    created_at timestamp(6) without time zone NOT NULL,
    updated_by uuid,
    updated_at timestamp(6) without time zone,
    deleted_by uuid,
    deleted_at timestamp(6) without time zone,
    replaced_player_id uuid
);

CREATE TABLE matches (
    id uuid NOT NULL,
    home_team_id uuid NOT NULL,
    away_team_id uuid NOT NULL,
    match_date timestamp(6) without time zone NOT NULL,
    location character varying(300),
    status character varying(20) NOT NULL,
    home_score integer,
    away_score integer,
    event_id uuid,
    id_court uuid,
    stage character varying(20),
    round_number integer,
    group_number integer,
    tie_number integer,
    leg_number integer,
    advancing_team_id uuid,
    created_by uuid,
    created_at timestamp(6) without time zone NOT NULL,
    updated_by uuid,
    updated_at timestamp(6) without time zone,
    deleted_by uuid,
    deleted_at timestamp(6) without time zone,
    home_penalty_score integer,
    away_penalty_score integer,
    result_recorded_at timestamp(6) without time zone,
    result_validated_at timestamp(6) without time zone,
    result_validated_by uuid
);

CREATE TABLE menu (
    id uuid NOT NULL,
    name character varying(255),
    description character varying(255),
    id_parent_menu uuid,
    "order" integer,
    url character varying(255),
    icon character varying(255),
    is_active boolean,
    nav_order smallint,
    description_translation_key character varying(255),
    name_translation_key character varying(255),
    created_by uuid,
    created_at timestamp(6) without time zone NOT NULL,
    updated_by uuid,
    updated_at timestamp(6) without time zone,
    deleted_by uuid,
    deleted_at timestamp(6) without time zone,
    owner_only boolean DEFAULT false NOT NULL,
    is_system boolean DEFAULT false NOT NULL,
    mobile_only boolean DEFAULT false NOT NULL,
    organization_only boolean DEFAULT false NOT NULL
);

CREATE TABLE organization_subscriptions (
    id uuid NOT NULL,
    created_at timestamp(6) without time zone NOT NULL,
    created_by uuid,
    deleted_at timestamp(6) without time zone,
    deleted_by uuid,
    updated_at timestamp(6) without time zone,
    updated_by uuid,
    access_override character varying(20) NOT NULL,
    organization_id uuid NOT NULL,
    override_note character varying(500),
    paid_until timestamp(6) without time zone,
    trial_ends_at timestamp(6) without time zone NOT NULL,
    paid_tier character varying(20),
    covered_plan character varying(20) DEFAULT 'PRO'::character varying NOT NULL,
    CONSTRAINT organization_subscriptions_access_override_check CHECK (((access_override)::text = ANY ((ARRAY['NONE'::character varying, 'FORCE_PRO'::character varying, 'FORCE_FREE'::character varying])::text[])))
);

CREATE TABLE organizations (
    id uuid NOT NULL,
    name character varying(150) NOT NULL,
    description character varying(500),
    status character varying(20) NOT NULL,
    created_by uuid,
    created_at timestamp(6) without time zone NOT NULL,
    updated_by uuid,
    updated_at timestamp(6) without time zone,
    deleted_by uuid,
    deleted_at timestamp(6) without time zone
);

CREATE TABLE password_reset_tokens (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    user_id uuid NOT NULL,
    token_hash character varying(64) NOT NULL,
    expires_at timestamp without time zone NOT NULL,
    used_at timestamp without time zone
);

CREATE TABLE payments (
    id uuid NOT NULL,
    created_at timestamp(6) without time zone NOT NULL,
    created_by uuid,
    deleted_at timestamp(6) without time zone,
    deleted_by uuid,
    updated_at timestamp(6) without time zone,
    updated_by uuid,
    amount_cents integer NOT NULL,
    client_transaction_id character varying(50) NOT NULL,
    currency character varying(3) NOT NULL,
    failure_reason character varying(300),
    organization_id uuid NOT NULL,
    paid_at timestamp(6) without time zone,
    period_days integer NOT NULL,
    provider character varying(20) NOT NULL,
    provider_payment_id character varying(100),
    provider_transaction_id character varying(100),
    status character varying(20) NOT NULL,
    note character varying(300),
    plan_tier character varying(20),
    CONSTRAINT payments_provider_check CHECK (((provider)::text = ANY ((ARRAY['SIMULATED'::character varying, 'PAYPHONE'::character varying])::text[]))),
    CONSTRAINT payments_status_check CHECK (((status)::text = ANY ((ARRAY['PENDING'::character varying, 'PAID'::character varying, 'FAILED'::character varying, 'EXPIRED'::character varying])::text[])))
);

CREATE TABLE permissions (
    id uuid NOT NULL,
    name character varying(255),
    description character varying(255),
    id_role uuid,
    description_translation_key character varying(255),
    name_translation_key character varying(255),
    created_by uuid,
    created_at timestamp(6) without time zone NOT NULL,
    updated_by uuid,
    updated_at timestamp(6) without time zone,
    deleted_by uuid,
    deleted_at timestamp(6) without time zone
);

CREATE TABLE player_photos (
    id uuid NOT NULL,
    player_id uuid NOT NULL,
    content_type character varying(50) NOT NULL,
    size_bytes integer NOT NULL,
    data bytea NOT NULL,
    created_by uuid,
    created_at timestamp(6) without time zone NOT NULL,
    updated_by uuid,
    updated_at timestamp(6) without time zone,
    deleted_by uuid,
    deleted_at timestamp(6) without time zone
);

CREATE TABLE players (
    id uuid NOT NULL,
    email character varying(255) NOT NULL,
    password_hash character varying(255),
    first_name character varying(100) NOT NULL,
    last_name character varying(100) NOT NULL,
    phone character varying(20),
    profile_photo_url character varying(500),
    status character varying(20) NOT NULL,
    created_by uuid,
    created_at timestamp(6) without time zone NOT NULL,
    updated_by uuid,
    updated_at timestamp(6) without time zone,
    deleted_by uuid,
    deleted_at timestamp(6) without time zone,
    gender character varying(10),
    birth_date date
);

CREATE TABLE roles (
    id uuid NOT NULL,
    name character varying(255),
    description character varying(255),
    description_translation_key character varying(255),
    name_translation_key character varying(255),
    created_by uuid,
    created_at timestamp(6) without time zone NOT NULL,
    updated_by uuid,
    updated_at timestamp(6) without time zone,
    deleted_by uuid,
    deleted_at timestamp(6) without time zone
);

CREATE TABLE roles_menu (
    id uuid NOT NULL,
    visible boolean,
    can_read boolean,
    can_creat boolean,
    can_update boolean,
    can_delete boolean,
    id_menu uuid,
    id_role uuid,
    created_by uuid,
    created_at timestamp(6) without time zone NOT NULL,
    updated_by uuid,
    updated_at timestamp(6) without time zone,
    deleted_by uuid,
    deleted_at timestamp(6) without time zone
);

CREATE TABLE sport_complexes (
    id uuid NOT NULL,
    name character varying(200) NOT NULL,
    description character varying(500),
    location character varying(500),
    description_translation_key character varying(255),
    name_translation_key character varying(255),
    created_by uuid,
    created_at timestamp(6) without time zone NOT NULL,
    updated_by uuid,
    updated_at timestamp(6) without time zone,
    deleted_by uuid,
    deleted_at timestamp(6) without time zone,
    latitude double precision,
    longitude double precision,
    organization_id uuid,
    CONSTRAINT chk_sport_complexes_coordinates CHECK ((((latitude IS NULL) AND (longitude IS NULL)) OR ((latitude IS NOT NULL) AND (longitude IS NOT NULL) AND ((latitude >= ('-90'::integer)::double precision) AND (latitude <= (90)::double precision)) AND ((longitude >= ('-180'::integer)::double precision) AND (longitude <= (180)::double precision)))))
);

CREATE TABLE system_settings (
    id uuid NOT NULL,
    organization_id uuid,
    match_wait_minutes integer NOT NULL,
    max_substitutions integer NOT NULL,
    draws_allowed boolean NOT NULL,
    extra_time_minutes integer NOT NULL,
    penalties_enabled boolean NOT NULL,
    dispute_window_hours integer NOT NULL,
    created_by uuid,
    created_at timestamp(6) without time zone NOT NULL,
    updated_by uuid,
    updated_at timestamp(6) without time zone,
    deleted_by uuid,
    deleted_at timestamp(6) without time zone
);

CREATE TABLE team_invitations (
    id uuid NOT NULL,
    email character varying(255) NOT NULL,
    team_id uuid NOT NULL,
    token character varying(500),
    type character varying(20) NOT NULL,
    status character varying(20) NOT NULL,
    expires_at timestamp(6) without time zone NOT NULL,
    created_by uuid,
    created_at timestamp(6) without time zone NOT NULL,
    updated_by uuid,
    updated_at timestamp(6) without time zone,
    deleted_by uuid,
    deleted_at timestamp(6) without time zone
);

CREATE TABLE team_members (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    player_id uuid NOT NULL,
    team_id uuid NOT NULL,
    organization_id uuid,
    is_captain boolean DEFAULT false NOT NULL,
    created_by uuid,
    created_at timestamp(6) without time zone NOT NULL,
    updated_by uuid,
    updated_at timestamp(6) without time zone,
    deleted_by uuid,
    deleted_at timestamp(6) without time zone,
    is_team_admin boolean DEFAULT false NOT NULL
);

CREATE TABLE teams (
    id uuid NOT NULL,
    name character varying(150) NOT NULL,
    logo_url character varying(500),
    category_id uuid,
    status character varying(20) NOT NULL,
    created_by uuid,
    created_at timestamp(6) without time zone NOT NULL,
    updated_by uuid,
    updated_at timestamp(6) without time zone,
    deleted_by uuid,
    deleted_at timestamp(6) without time zone,
    organization_id uuid,
    join_code character varying(12)
);

CREATE TABLE teams_events (
    id uuid NOT NULL,
    group_number integer,
    seed integer,
    event_id uuid,
    team_id uuid,
    created_by uuid,
    created_at timestamp(6) without time zone NOT NULL,
    updated_by uuid,
    updated_at timestamp(6) without time zone,
    deleted_by uuid,
    deleted_at timestamp(6) without time zone
);

CREATE TABLE users (
    id uuid NOT NULL,
    created_at timestamp(6) without time zone NOT NULL,
    created_by uuid,
    updated_at timestamp(6) without time zone,
    updated_by uuid,
    deleted_at timestamp(6) without time zone,
    deleted_by uuid,
    email character varying(255),
    first_name character varying(255),
    id_role uuid,
    last_name character varying(255),
    middle_name character varying(255),
    password character varying(255),
    second_last_name character varying(255),
    username character varying(255),
    organization_id uuid,
    email_verified_at timestamp(6) without time zone,
    tokens_valid_after timestamp(6) without time zone,
    suspended_at timestamp(6) without time zone,
    gender character varying(10),
    birth_date date
);

CREATE TABLE users_roles (
    id uuid NOT NULL,
    id_role uuid,
    id_user uuid,
    created_by uuid,
    created_at timestamp(6) without time zone NOT NULL,
    updated_by uuid,
    updated_at timestamp(6) without time zone,
    deleted_by uuid,
    deleted_at timestamp(6) without time zone
);

ALTER TABLE ONLY actions
    ADD CONSTRAINT actions_pkey PRIMARY KEY (id);

ALTER TABLE ONLY billing_plan_capabilities
    ADD CONSTRAINT billing_plan_capabilities_pkey PRIMARY KEY (plan_id, capability);

ALTER TABLE ONLY billing_plan_limits
    ADD CONSTRAINT billing_plan_limits_pkey PRIMARY KEY (plan_id, feature);

ALTER TABLE ONLY billing_plan_term_prices
    ADD CONSTRAINT billing_plan_term_prices_pkey PRIMARY KEY (plan_id, term);

ALTER TABLE ONLY billing_plans
    ADD CONSTRAINT billing_plans_pkey PRIMARY KEY (id);

ALTER TABLE ONLY categories
    ADD CONSTRAINT categories_pkey PRIMARY KEY (id);

ALTER TABLE ONLY courts
    ADD CONSTRAINT courts_pkey PRIMARY KEY (id);

ALTER TABLE ONLY email_verification_tokens
    ADD CONSTRAINT email_verification_tokens_pkey PRIMARY KEY (id);

ALTER TABLE ONLY email_verification_tokens
    ADD CONSTRAINT email_verification_tokens_token_hash_key UNIQUE (token_hash);

ALTER TABLE ONLY event_schedule_config
    ADD CONSTRAINT event_schedule_config_pkey PRIMARY KEY (id);

ALTER TABLE ONLY events_categories
    ADD CONSTRAINT events_categories_pkey PRIMARY KEY (id);

ALTER TABLE ONLY events_formats
    ADD CONSTRAINT events_formats_pkey PRIMARY KEY (id);

ALTER TABLE ONLY events
    ADD CONSTRAINT events_pkey PRIMARY KEY (id);

ALTER TABLE ONLY events_sport_complexes
    ADD CONSTRAINT events_sport_complexes_pkey PRIMARY KEY (id);

ALTER TABLE ONLY events_types
    ADD CONSTRAINT events_types_pkey PRIMARY KEY (id);

ALTER TABLE ONLY holidays
    ADD CONSTRAINT holidays_pkey PRIMARY KEY (id);

ALTER TABLE ONLY match_attendances
    ADD CONSTRAINT match_attendances_pkey PRIMARY KEY (id);

ALTER TABLE ONLY match_details
    ADD CONSTRAINT match_details_pkey PRIMARY KEY (id);

ALTER TABLE ONLY match_disputes
    ADD CONSTRAINT match_disputes_pkey PRIMARY KEY (id);

ALTER TABLE ONLY match_events
    ADD CONSTRAINT match_events_pkey PRIMARY KEY (id);

ALTER TABLE ONLY matches
    ADD CONSTRAINT matches_pkey PRIMARY KEY (id);

ALTER TABLE ONLY menu
    ADD CONSTRAINT menu_pkey PRIMARY KEY (id);

ALTER TABLE ONLY organization_subscriptions
    ADD CONSTRAINT organization_subscriptions_pkey PRIMARY KEY (id);

ALTER TABLE ONLY organizations
    ADD CONSTRAINT organizations_pkey PRIMARY KEY (id);

ALTER TABLE ONLY password_reset_tokens
    ADD CONSTRAINT password_reset_tokens_pkey PRIMARY KEY (id);

ALTER TABLE ONLY password_reset_tokens
    ADD CONSTRAINT password_reset_tokens_token_hash_key UNIQUE (token_hash);

ALTER TABLE ONLY payments
    ADD CONSTRAINT payments_pkey PRIMARY KEY (id);

ALTER TABLE ONLY permissions
    ADD CONSTRAINT permissions_pkey PRIMARY KEY (id);

ALTER TABLE ONLY player_photos
    ADD CONSTRAINT player_photos_pkey PRIMARY KEY (id);

ALTER TABLE ONLY player_photos
    ADD CONSTRAINT player_photos_player_id_key UNIQUE (player_id);

ALTER TABLE ONLY players
    ADD CONSTRAINT players_email_key UNIQUE (email);

ALTER TABLE ONLY players
    ADD CONSTRAINT players_pkey PRIMARY KEY (id);

ALTER TABLE ONLY roles_menu
    ADD CONSTRAINT roles_menu_pkey PRIMARY KEY (id);

ALTER TABLE ONLY roles
    ADD CONSTRAINT roles_pkey PRIMARY KEY (id);

ALTER TABLE ONLY sport_complexes
    ADD CONSTRAINT sport_complexes_pkey PRIMARY KEY (id);

ALTER TABLE ONLY system_settings
    ADD CONSTRAINT system_settings_pkey PRIMARY KEY (id);

ALTER TABLE ONLY team_invitations
    ADD CONSTRAINT team_invitations_pkey PRIMARY KEY (id);

ALTER TABLE ONLY team_invitations
    ADD CONSTRAINT team_invitations_token_key UNIQUE (token);

ALTER TABLE ONLY team_members
    ADD CONSTRAINT team_members_pkey PRIMARY KEY (id);

ALTER TABLE ONLY teams_events
    ADD CONSTRAINT teams_events_pkey PRIMARY KEY (id);

ALTER TABLE ONLY teams
    ADD CONSTRAINT teams_pkey PRIMARY KEY (id);

ALTER TABLE ONLY users
    ADD CONSTRAINT users_pkey PRIMARY KEY (id);

ALTER TABLE ONLY users_roles
    ADD CONSTRAINT users_roles_pkey PRIMARY KEY (id);

CREATE INDEX idx_categories_organization ON categories USING btree (organization_id);

CREATE INDEX idx_courts_organization ON courts USING btree (organization_id);

CREATE INDEX idx_email_verification_tokens_expires_at ON email_verification_tokens USING btree (expires_at);

CREATE INDEX idx_email_verification_tokens_user_id ON email_verification_tokens USING btree (user_id);

CREATE INDEX idx_events_formats_organization ON events_formats USING btree (organization_id);

CREATE INDEX idx_events_organization ON events USING btree (organization_id);

CREATE INDEX idx_events_public ON events USING btree (id) WHERE ((is_public = true) AND (deleted_at IS NULL));

CREATE INDEX idx_events_sport_complexes_complex ON events_sport_complexes USING btree (id_sport_complex) WHERE (deleted_at IS NULL);

CREATE INDEX idx_holidays_organization ON holidays USING btree (organization_id);

CREATE INDEX idx_match_attendances_match_id ON match_attendances USING btree (match_id);

CREATE INDEX idx_match_disputes_match_id ON match_disputes USING btree (match_id) WHERE (deleted_at IS NULL);

CREATE INDEX idx_match_disputes_status_created ON match_disputes USING btree (status, created_at DESC) WHERE (deleted_at IS NULL);

CREATE INDEX idx_match_disputes_team_id ON match_disputes USING btree (team_id) WHERE (deleted_at IS NULL);

CREATE INDEX idx_match_events_player_id ON match_events USING btree (player_id) WHERE (deleted_at IS NULL);

CREATE INDEX idx_matches_court_date ON matches USING btree (id_court, match_date) WHERE (deleted_at IS NULL);

CREATE INDEX idx_password_reset_tokens_expires_at ON password_reset_tokens USING btree (expires_at);

CREATE INDEX idx_password_reset_tokens_user_id ON password_reset_tokens USING btree (user_id);

CREATE INDEX idx_payments_organization_created ON payments USING btree (organization_id, created_at DESC);

CREATE INDEX idx_payments_status_created ON payments USING btree (status, created_at);

CREATE INDEX idx_sport_complexes_organization ON sport_complexes USING btree (organization_id);

CREATE INDEX idx_team_members_player ON team_members USING btree (player_id) WHERE (deleted_at IS NULL);

CREATE INDEX idx_team_members_team ON team_members USING btree (team_id) WHERE (deleted_at IS NULL);

CREATE INDEX idx_team_members_team_admin ON team_members USING btree (team_id) WHERE ((is_team_admin = true) AND (deleted_at IS NULL));

CREATE INDEX idx_teams_organization ON teams USING btree (organization_id);

CREATE INDEX idx_users_organization ON users USING btree (organization_id);

CREATE INDEX ix_users_active_list_order ON users USING btree (first_name, last_name, email, id) WHERE (deleted_at IS NULL);

CREATE INDEX ix_users_email ON users USING btree (email);

CREATE INDEX ix_users_roles_role_user ON users_roles USING btree (id_role, id_user) WHERE (deleted_at IS NULL);

CREATE INDEX ix_users_roles_user ON users_roles USING btree (id_user) WHERE (deleted_at IS NULL);

CREATE INDEX ix_users_search_text_trgm ON users USING gin (users_search_text(first_name, middle_name, last_name, second_last_name, username, email) gin_trgm_ops) WHERE (deleted_at IS NULL);

CREATE INDEX ix_users_username ON users USING btree (username);

CREATE UNIQUE INDEX uq_billing_plans_tier ON billing_plans USING btree (tier) WHERE (deleted_at IS NULL);

CREATE UNIQUE INDEX uq_events_sport_complexes_active ON events_sport_complexes USING btree (id_event, id_sport_complex) WHERE (deleted_at IS NULL);

CREATE UNIQUE INDEX uq_organization_subscriptions_organization ON organization_subscriptions USING btree (organization_id) WHERE (deleted_at IS NULL);

CREATE UNIQUE INDEX uq_payments_client_transaction ON payments USING btree (client_transaction_id);

CREATE UNIQUE INDEX uq_teams_events_active ON teams_events USING btree (event_id, team_id) WHERE (deleted_at IS NULL);

CREATE UNIQUE INDEX ux_email_verification_tokens_user_unused ON email_verification_tokens USING btree (user_id) WHERE (used_at IS NULL);

CREATE UNIQUE INDEX ux_match_attendances_match_player ON match_attendances USING btree (match_id, player_id) WHERE (deleted_at IS NULL);

CREATE UNIQUE INDEX ux_match_disputes_open_per_team ON match_disputes USING btree (match_id, team_id) WHERE (((status)::text = 'OPEN'::text) AND (deleted_at IS NULL));

CREATE UNIQUE INDEX ux_password_reset_tokens_user_unused ON password_reset_tokens USING btree (user_id) WHERE (used_at IS NULL);

CREATE UNIQUE INDEX ux_system_settings_organization ON system_settings USING btree (organization_id) WHERE ((organization_id IS NOT NULL) AND (deleted_at IS NULL));

CREATE UNIQUE INDEX ux_system_settings_platform ON system_settings USING btree ((1)) WHERE ((organization_id IS NULL) AND (deleted_at IS NULL));

CREATE UNIQUE INDEX ux_team_members_player_organization ON team_members USING btree (player_id, COALESCE(organization_id, '00000000-0000-0000-0000-000000000000'::uuid)) WHERE (deleted_at IS NULL);

CREATE UNIQUE INDEX ux_team_members_team_captain ON team_members USING btree (team_id) WHERE ((is_captain = true) AND (deleted_at IS NULL));

CREATE UNIQUE INDEX ux_teams_join_code ON teams USING btree (join_code) WHERE ((join_code IS NOT NULL) AND (deleted_at IS NULL));

CREATE UNIQUE INDEX ux_teams_organization_name ON teams USING btree (COALESCE(organization_id, '00000000-0000-0000-0000-000000000000'::uuid), name);

ALTER TABLE ONLY billing_plan_term_prices
    ADD CONSTRAINT billing_plan_term_prices_plan_id_fkey FOREIGN KEY (plan_id) REFERENCES billing_plans(id);

ALTER TABLE ONLY email_verification_tokens
    ADD CONSTRAINT email_verification_tokens_user_id_fkey FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE;

ALTER TABLE ONLY billing_plan_limits
    ADD CONSTRAINT fk4xqetphvfb9j102botp5oe61i FOREIGN KEY (plan_id) REFERENCES billing_plans(id);

ALTER TABLE ONLY events_categories
    ADD CONSTRAINT fk_categories_events_categories_1 FOREIGN KEY (id_category) REFERENCES categories(id);

ALTER TABLE ONLY categories
    ADD CONSTRAINT fk_categories_organization FOREIGN KEY (organization_id) REFERENCES organizations(id);

ALTER TABLE ONLY courts
    ADD CONSTRAINT fk_courts_organization FOREIGN KEY (organization_id) REFERENCES organizations(id);

ALTER TABLE ONLY courts
    ADD CONSTRAINT fk_courts_sport_complexes FOREIGN KEY (id_sport_complex) REFERENCES sport_complexes(id);

ALTER TABLE ONLY event_schedule_config
    ADD CONSTRAINT fk_event_schedule_config_court FOREIGN KEY (court_id) REFERENCES courts(id);

ALTER TABLE ONLY event_schedule_config
    ADD CONSTRAINT fk_event_schedule_config_event FOREIGN KEY (event_id) REFERENCES events(id);

ALTER TABLE ONLY events_categories
    ADD CONSTRAINT fk_events_events_categories_2 FOREIGN KEY (id_event) REFERENCES events(id);

ALTER TABLE ONLY events
    ADD CONSTRAINT fk_events_formats_events FOREIGN KEY (id_event_format) REFERENCES events_formats(id);

ALTER TABLE ONLY events_formats
    ADD CONSTRAINT fk_events_formats_organization FOREIGN KEY (organization_id) REFERENCES organizations(id);

ALTER TABLE ONLY events
    ADD CONSTRAINT fk_events_organization FOREIGN KEY (organization_id) REFERENCES organizations(id);

ALTER TABLE ONLY events_sport_complexes
    ADD CONSTRAINT fk_events_sport_complexes_complex FOREIGN KEY (id_sport_complex) REFERENCES sport_complexes(id);

ALTER TABLE ONLY events_sport_complexes
    ADD CONSTRAINT fk_events_sport_complexes_event FOREIGN KEY (id_event) REFERENCES events(id);

ALTER TABLE ONLY teams_events
    ADD CONSTRAINT fk_events_teams_events_1 FOREIGN KEY (event_id) REFERENCES events(id);

ALTER TABLE ONLY events
    ADD CONSTRAINT fk_events_types_events FOREIGN KEY (id_event_type) REFERENCES events_types(id);

ALTER TABLE ONLY holidays
    ADD CONSTRAINT fk_holidays_organization FOREIGN KEY (organization_id) REFERENCES organizations(id);

ALTER TABLE ONLY match_details
    ADD CONSTRAINT fk_match_details_actions_2 FOREIGN KEY (id_action) REFERENCES actions(id);

ALTER TABLE ONLY match_details
    ADD CONSTRAINT fk_match_details_matches_1 FOREIGN KEY (id_match) REFERENCES matches(id);

ALTER TABLE ONLY permissions
    ADD CONSTRAINT fk_permissions_roles_1 FOREIGN KEY (id_role) REFERENCES roles(id);

ALTER TABLE ONLY roles_menu
    ADD CONSTRAINT fk_roles_menu_menu_2 FOREIGN KEY (id_menu) REFERENCES menu(id);

ALTER TABLE ONLY roles_menu
    ADD CONSTRAINT fk_roles_menu_roles_1 FOREIGN KEY (id_role) REFERENCES roles(id);

ALTER TABLE ONLY sport_complexes
    ADD CONSTRAINT fk_sport_complexes_organization FOREIGN KEY (organization_id) REFERENCES organizations(id);

ALTER TABLE ONLY teams
    ADD CONSTRAINT fk_teams_organization FOREIGN KEY (organization_id) REFERENCES organizations(id);

ALTER TABLE ONLY team_invitations
    ADD CONSTRAINT fk_teams_team_invitations FOREIGN KEY (team_id) REFERENCES teams(id);

ALTER TABLE ONLY teams_events
    ADD CONSTRAINT fk_teams_teams_events_2 FOREIGN KEY (team_id) REFERENCES teams(id);

ALTER TABLE ONLY users
    ADD CONSTRAINT fk_users_organization FOREIGN KEY (organization_id) REFERENCES organizations(id);

ALTER TABLE ONLY users_roles
    ADD CONSTRAINT fk_users_roles_roles_2 FOREIGN KEY (id_role) REFERENCES roles(id);

ALTER TABLE ONLY users_roles
    ADD CONSTRAINT fk_users_roles_users_1 FOREIGN KEY (id_user) REFERENCES users(id);

ALTER TABLE ONLY billing_plan_capabilities
    ADD CONSTRAINT fkk4ww4nct47lx9c9c82apqyim FOREIGN KEY (plan_id) REFERENCES billing_plans(id);

ALTER TABLE ONLY match_attendances
    ADD CONSTRAINT match_attendances_match_id_fkey FOREIGN KEY (match_id) REFERENCES matches(id) ON DELETE CASCADE;

ALTER TABLE ONLY match_attendances
    ADD CONSTRAINT match_attendances_player_id_fkey FOREIGN KEY (player_id) REFERENCES players(id) ON DELETE CASCADE;

ALTER TABLE ONLY match_disputes
    ADD CONSTRAINT match_disputes_match_id_fkey FOREIGN KEY (match_id) REFERENCES matches(id) ON DELETE CASCADE;

ALTER TABLE ONLY password_reset_tokens
    ADD CONSTRAINT password_reset_tokens_user_id_fkey FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE;

ALTER TABLE ONLY player_photos
    ADD CONSTRAINT player_photos_player_id_fkey FOREIGN KEY (player_id) REFERENCES players(id) ON DELETE CASCADE;

ALTER TABLE ONLY team_members
    ADD CONSTRAINT team_members_player_id_fkey FOREIGN KEY (player_id) REFERENCES players(id) ON DELETE CASCADE;

ALTER TABLE ONLY team_members
    ADD CONSTRAINT team_members_team_id_fkey FOREIGN KEY (team_id) REFERENCES teams(id);


-- ==================== Datos iniciales ====================

-- roles
INSERT INTO roles (id, name, description, description_translation_key, name_translation_key, created_by, created_at, updated_by, updated_at, deleted_by, deleted_at) VALUES ('${admin_role_id}', 'Administrador', 'Administra los campeonatos de su organización', NULL, NULL, NULL, '2026-11-22 11:44:04', NULL, '2026-11-22 11:44:05', NULL, NULL);
INSERT INTO roles (id, name, description, description_translation_key, name_translation_key, created_by, created_at, updated_by, updated_at, deleted_by, deleted_at) VALUES ('${owner_role_id}', 'Propietario', 'Propietario de la plataforma: ve y gestiona todas las organizaciones', NULL, NULL, NULL, '2026-11-22 11:44:05', NULL, '2026-11-22 11:44:05', NULL, NULL);
INSERT INTO roles (id, name, description, description_translation_key, name_translation_key, created_by, created_at, updated_by, updated_at, deleted_by, deleted_at) VALUES ('${mobile_user_role_id}', 'Usuario', 'Quienes usan la app móvil porque participan en eventos: jugadores y capitanes', NULL, NULL, NULL, '2026-11-22 11:44:05', NULL, '2026-11-22 11:44:05', NULL, NULL);
INSERT INTO roles (id, name, description, description_translation_key, name_translation_key, created_by, created_at, updated_by, updated_at, deleted_by, deleted_at) VALUES ('${team_manager_role_id}', 'Dirigente de equipo', 'Un usuario de la app que además dirige un equipo: puede avisar de un problema con el resultado de un partido de su equipo', NULL, NULL, NULL, '2026-11-22 11:44:06', NULL, '2026-11-22 11:44:06', NULL, NULL);

-- menu
INSERT INTO menu (id, name, description, id_parent_menu, "order", url, icon, is_active, nav_order, description_translation_key, name_translation_key, created_by, created_at, updated_by, updated_at, deleted_by, deleted_at, owner_only, is_system, mobile_only, organization_only) VALUES ('65726b01-a10d-43e3-979d-3dc418c9cf79', 'Dashboard', 'Resumen general de la plataforma', NULL, 0, '/dashboard', 'cilSpeedometer', true, NULL, 'menu.admin.dashboard_description', 'menu.admin.dashboard', NULL, '2026-11-22 11:44:04', NULL, '2026-11-22 11:44:05', NULL, NULL, false, false, false, false);
INSERT INTO menu (id, name, description, id_parent_menu, "order", url, icon, is_active, nav_order, description_translation_key, name_translation_key, created_by, created_at, updated_by, updated_at, deleted_by, deleted_at, owner_only, is_system, mobile_only, organization_only) VALUES ('7ea3f951-cd84-47e3-b4d4-b31cf17a26b2', 'Competición', 'Eventos, formatos de juego y días sin juego', NULL, 2, NULL, 'cilSoccer', true, NULL, 'menu.admin.group_competition_description', 'menu.admin.group_competition', NULL, '2026-11-22 11:44:05', NULL, '2026-11-22 11:44:05', NULL, NULL, false, false, false, false);
INSERT INTO menu (id, name, description, id_parent_menu, "order", url, icon, is_active, nav_order, description_translation_key, name_translation_key, created_by, created_at, updated_by, updated_at, deleted_by, deleted_at, owner_only, is_system, mobile_only, organization_only) VALUES ('abcb7eb3-cd41-4639-b9cc-14bd09cdb7b8', 'Equipos y categorías', 'Equipos, sus jugadores y las categorías en que compiten', NULL, 4, NULL, 'cilGroup', true, NULL, 'menu.admin.group_teams_description', 'menu.admin.group_teams', NULL, '2026-11-22 11:44:05', NULL, '2026-11-22 11:44:05', NULL, NULL, false, false, false, false);
INSERT INTO menu (id, name, description, id_parent_menu, "order", url, icon, is_active, nav_order, description_translation_key, name_translation_key, created_by, created_at, updated_by, updated_at, deleted_by, deleted_at, owner_only, is_system, mobile_only, organization_only) VALUES ('c492d86c-9f9f-4070-a68d-859e90ce384e', 'Instalaciones', 'Complejos deportivos y las canchas donde se juega', NULL, 5, NULL, 'cilHouse', true, NULL, 'menu.admin.group_facilities_description', 'menu.admin.group_facilities', NULL, '2026-11-22 11:44:05', NULL, '2026-11-22 11:44:05', NULL, NULL, false, false, false, false);
INSERT INTO menu (id, name, description, id_parent_menu, "order", url, icon, is_active, nav_order, description_translation_key, name_translation_key, created_by, created_at, updated_by, updated_at, deleted_by, deleted_at, owner_only, is_system, mobile_only, organization_only) VALUES ('6c292121-b110-496f-ad0f-4ebf6acd33d2', 'Plataforma', 'Lo que solo gestiona el propietario de la plataforma', NULL, 7, NULL, 'cilSettings', true, NULL, 'menu.admin.group_platform_description', 'menu.admin.group_platform', NULL, '2026-11-22 11:44:05', NULL, '2026-11-22 11:44:05', NULL, NULL, true, false, false, false);
INSERT INTO menu (id, name, description, id_parent_menu, "order", url, icon, is_active, nav_order, description_translation_key, name_translation_key, created_by, created_at, updated_by, updated_at, deleted_by, deleted_at, owner_only, is_system, mobile_only, organization_only) VALUES ('d67b05aa-55c5-4dda-b3f2-fbbc41c6f788', 'Inicio', 'Pantalla de inicio de la app móvil', '7da67269-516d-4bda-9ef3-86bc601c1e54', 0, '/home', 'home', true, 1, 'menu.home_description', 'menu.home', NULL, '2026-11-22 11:44:05', NULL, '2026-11-25 14:11:16', NULL, NULL, false, false, true, false);
INSERT INTO menu (id, name, description, id_parent_menu, "order", url, icon, is_active, nav_order, description_translation_key, name_translation_key, created_by, created_at, updated_by, updated_at, deleted_by, deleted_at, owner_only, is_system, mobile_only, organization_only) VALUES ('352be2af-40db-4deb-9fc1-b4d163467c67', 'Eventos', 'Gestión de eventos deportivos', '7ea3f951-cd84-47e3-b4d4-b31cf17a26b2', 0, '/events', 'cilCalendar', true, 4, 'menu.admin.events_description', 'menu.admin.events', NULL, '2026-11-22 11:44:04', NULL, '2026-11-22 11:44:05', NULL, NULL, false, false, false, false);
INSERT INTO menu (id, name, description, id_parent_menu, "order", url, icon, is_active, nav_order, description_translation_key, name_translation_key, created_by, created_at, updated_by, updated_at, deleted_by, deleted_at, owner_only, is_system, mobile_only, organization_only) VALUES ('d7fb5388-c98e-40af-a90c-7e0e8d04a311', 'Equipos', 'Gestión de equipos deportivos', 'abcb7eb3-cd41-4639-b9cc-14bd09cdb7b8', 0, '/teams', 'cilShieldAlt', true, 3, 'menu.admin.teams_description', 'menu.admin.teams', NULL, '2026-11-22 11:44:04', NULL, '2026-11-22 11:44:05', NULL, NULL, false, false, false, false);
INSERT INTO menu (id, name, description, id_parent_menu, "order", url, icon, is_active, nav_order, description_translation_key, name_translation_key, created_by, created_at, updated_by, updated_at, deleted_by, deleted_at, owner_only, is_system, mobile_only, organization_only) VALUES ('9408861a-1da8-4547-bc6b-541746d30c8e', 'Formatos de evento', 'Gestión de los formatos de juego de los eventos', '7ea3f951-cd84-47e3-b4d4-b31cf17a26b2', 1, '/event-formats', 'cilList', true, NULL, 'menu.admin.event_formats_description', 'menu.admin.event_formats', NULL, '2026-11-22 11:44:04', NULL, '2026-11-22 11:44:05', NULL, NULL, false, false, false, false);
INSERT INTO menu (id, name, description, id_parent_menu, "order", url, icon, is_active, nav_order, description_translation_key, name_translation_key, created_by, created_at, updated_by, updated_at, deleted_by, deleted_at, owner_only, is_system, mobile_only, organization_only) VALUES ('272ecb5e-90eb-4849-a38b-05b0a736dd1c', 'Categorías', 'Gestión de las categorías de equipos y eventos', 'abcb7eb3-cd41-4639-b9cc-14bd09cdb7b8', 1, '/categories', 'cilTags', true, NULL, 'menu.admin.categories_description', 'menu.admin.categories', NULL, '2026-11-22 11:44:04', NULL, '2026-11-22 11:44:05', NULL, NULL, false, false, false, false);
INSERT INTO menu (id, name, description, id_parent_menu, "order", url, icon, is_active, nav_order, description_translation_key, name_translation_key, created_by, created_at, updated_by, updated_at, deleted_by, deleted_at, owner_only, is_system, mobile_only, organization_only) VALUES ('5c9f9a9a-9807-466a-bb12-7f89aab2f820', 'Complejos deportivos', 'Gestión de los complejos deportivos, su ubicación en el mapa y sus canchas', 'c492d86c-9f9f-4070-a68d-859e90ce384e', 0, '/sport-complexes', 'cilMap', true, NULL, 'menu.admin.sport_complexes_description', 'menu.admin.sport_complexes', NULL, '2026-11-22 11:44:05', NULL, '2026-11-22 11:44:05', NULL, NULL, false, false, false, false);
INSERT INTO menu (id, name, description, id_parent_menu, "order", url, icon, is_active, nav_order, description_translation_key, name_translation_key, created_by, created_at, updated_by, updated_at, deleted_by, deleted_at, owner_only, is_system, mobile_only, organization_only) VALUES ('722882ca-6b5b-400d-9dcb-28ed76b55b83', 'Mi plan', 'Tu plan, cuántos días te quedan y el pago para pasar a Pro', NULL, 8, '/my-plan', 'cilWallet', true, NULL, 'menu.admin.my_plan_description', 'menu.admin.my_plan', NULL, '2026-12-14 21:52:51', NULL, '2026-12-15 19:47:05', NULL, NULL, false, false, false, true);
INSERT INTO menu (id, name, description, id_parent_menu, "order", url, icon, is_active, nav_order, description_translation_key, name_translation_key, created_by, created_at, updated_by, updated_at, deleted_by, deleted_at, owner_only, is_system, mobile_only, organization_only) VALUES ('c6d39f8d-f221-49f1-9835-2d78fa6cca21', 'Roles y permisos', 'Crear y renombrar roles y escribir los permisos de cada uno', '6c292121-b110-496f-ad0f-4ebf6acd33d2', 2, '/roles', 'cilBadge', true, NULL, 'menu.admin.roles_description', 'menu.admin.roles', NULL, '2026-11-22 11:44:06', NULL, '2026-11-22 11:44:06', NULL, NULL, true, false, false, false);
INSERT INTO menu (id, name, description, id_parent_menu, "order", url, icon, is_active, nav_order, description_translation_key, name_translation_key, created_by, created_at, updated_by, updated_at, deleted_by, deleted_at, owner_only, is_system, mobile_only, organization_only) VALUES ('4982aba3-9b01-4627-b90f-f3dc64caa7c6', 'Configuración', 'Reglas de los partidos: empates, penales, cambios y disputas', '7ea3f951-cd84-47e3-b4d4-b31cf17a26b2', 3, '/settings', 'cilSettings', true, NULL, 'menu.admin.settings_description', 'menu.admin.settings', NULL, '2026-11-22 11:44:06', NULL, '2026-11-22 11:44:06', NULL, NULL, false, false, false, false);
INSERT INTO menu (id, name, description, id_parent_menu, "order", url, icon, is_active, nav_order, description_translation_key, name_translation_key, created_by, created_at, updated_by, updated_at, deleted_by, deleted_at, owner_only, is_system, mobile_only, organization_only) VALUES ('e768e6e3-4c46-4785-ad92-9cfe3984b3cd', 'Disputas', 'Quejas de los equipos contra el resultado de un partido', '7ea3f951-cd84-47e3-b4d4-b31cf17a26b2', 4, '/disputes', 'cilWarning', true, NULL, 'menu.admin.disputes_description', 'menu.admin.disputes', NULL, '2026-11-22 11:44:06', NULL, '2026-11-22 11:44:06', NULL, NULL, false, false, false, false);
INSERT INTO menu (id, name, description, id_parent_menu, "order", url, icon, is_active, nav_order, description_translation_key, name_translation_key, created_by, created_at, updated_by, updated_at, deleted_by, deleted_at, owner_only, is_system, mobile_only, organization_only) VALUES ('6482a339-c012-4c77-89f8-39b7906bfaf4', 'Partidos', 'Todos los partidos de la competición, de solo lectura', 'dc2edf58-264f-4711-a60b-ff4b922e8fc2', 0, '/matches', 'sports_soccer', true, NULL, 'menu.matches_description', 'home.action_my_matches', NULL, '2026-11-22 11:44:05', NULL, '2026-11-25 14:11:16', NULL, NULL, false, false, true, false);
INSERT INTO menu (id, name, description, id_parent_menu, "order", url, icon, is_active, nav_order, description_translation_key, name_translation_key, created_by, created_at, updated_by, updated_at, deleted_by, deleted_at, owner_only, is_system, mobile_only, organization_only) VALUES ('f5daea00-3612-429e-833a-c1a5e7e7125d', 'Auditoría', 'Quién creó, cambió o borró cada registro y cuándo', '783f3d4e-50cb-4f0d-bbbe-ea2e8d117d60', 2, '/audit', 'cilHistory', true, NULL, 'menu.admin.audit_description', 'menu.admin.audit', NULL, '2026-11-22 11:44:06', NULL, '2026-11-22 11:44:06', NULL, NULL, false, false, false, false);
INSERT INTO menu (id, name, description, id_parent_menu, "order", url, icon, is_active, nav_order, description_translation_key, name_translation_key, created_by, created_at, updated_by, updated_at, deleted_by, deleted_at, owner_only, is_system, mobile_only, organization_only) VALUES ('0b046d36-20f9-4bb0-82bd-703dfceaf3a7', 'Perfil', 'Los datos de la cuenta y el cambio de contraseña', '7da67269-516d-4bda-9ef3-86bc601c1e54', 1, '/profile', 'person', true, 5, 'menu.profile_description', 'menu.profile', NULL, '2026-11-22 11:44:05', NULL, '2026-11-25 14:11:16', NULL, NULL, false, false, true, false);
INSERT INTO menu (id, name, description, id_parent_menu, "order", url, icon, is_active, nav_order, description_translation_key, name_translation_key, created_by, created_at, updated_by, updated_at, deleted_by, deleted_at, owner_only, is_system, mobile_only, organization_only) VALUES ('f7732969-acc1-4e9a-96b6-d18ffc1f2392', 'Organizaciones', 'Los clientes de la plataforma y su estado', '783f3d4e-50cb-4f0d-bbbe-ea2e8d117d60', 1, '/organizations', 'cilBuilding', true, NULL, 'menu.admin.organizations_description', 'menu.admin.organizations', NULL, '2026-11-22 11:44:05', NULL, '2026-11-22 11:44:05', NULL, NULL, true, false, false, false);
INSERT INTO menu (id, name, description, id_parent_menu, "order", url, icon, is_active, nav_order, description_translation_key, name_translation_key, created_by, created_at, updated_by, updated_at, deleted_by, deleted_at, owner_only, is_system, mobile_only, organization_only) VALUES ('5cd3be7b-d492-47b8-9a12-ec47b1baaf99', 'Menú por rol', 'Qué opciones del menú ve cada rol', '6c292121-b110-496f-ad0f-4ebf6acd33d2', 0, '/role-menus', 'cilLockLocked', true, NULL, 'menu.admin.role_menus_description', 'menu.admin.role_menus', NULL, '2026-11-22 11:44:05', NULL, '2026-11-22 11:44:05', NULL, NULL, true, true, false, false);
INSERT INTO menu (id, name, description, id_parent_menu, "order", url, icon, is_active, nav_order, description_translation_key, name_translation_key, created_by, created_at, updated_by, updated_at, deleted_by, deleted_at, owner_only, is_system, mobile_only, organization_only) VALUES ('889dc414-3d5c-4231-98a4-eaab0d2370a1', 'Menús', 'Crear, editar y ordenar las opciones del menú', '6c292121-b110-496f-ad0f-4ebf6acd33d2', 1, '/menus', 'cilSitemap', true, NULL, 'menu.admin.menus_description', 'menu.admin.menus', NULL, '2026-11-22 11:44:05', NULL, '2026-11-22 11:44:05', NULL, NULL, true, true, false, false);
INSERT INTO menu (id, name, description, id_parent_menu, "order", url, icon, is_active, nav_order, description_translation_key, name_translation_key, created_by, created_at, updated_by, updated_at, deleted_by, deleted_at, owner_only, is_system, mobile_only, organization_only) VALUES ('aad9af5f-8f85-4597-b32c-d79403ee1dad', 'Usuarios', 'Gestión de usuarios del sistema', '783f3d4e-50cb-4f0d-bbbe-ea2e8d117d60', 0, '/users', 'cilPeople', true, NULL, 'menu.admin.users_description', 'menu.admin.users', NULL, '2026-11-22 11:44:04', NULL, '2026-11-22 11:44:05', NULL, NULL, false, false, false, false);
INSERT INTO menu (id, name, description, id_parent_menu, "order", url, icon, is_active, nav_order, description_translation_key, name_translation_key, created_by, created_at, updated_by, updated_at, deleted_by, deleted_at, owner_only, is_system, mobile_only, organization_only) VALUES ('7da67269-516d-4bda-9ef3-86bc601c1e54', 'App móvil', 'Lo que ve solo el rol Usuario en la app móvil: inicio y perfil', NULL, 6, NULL, 'cilMobile', true, NULL, 'menu.admin.group_mobile_app_description', 'menu.admin.group_mobile_app', NULL, '2026-11-22 11:44:05', NULL, '2026-11-25 14:11:16', NULL, NULL, false, false, true, false);
INSERT INTO menu (id, name, description, id_parent_menu, "order", url, icon, is_active, nav_order, description_translation_key, name_translation_key, created_by, created_at, updated_by, updated_at, deleted_by, deleted_at, owner_only, is_system, mobile_only, organization_only) VALUES ('783f3d4e-50cb-4f0d-bbbe-ea2e8d117d60', 'Usuarios y organizaciones', 'Las cuentas de la plataforma y los clientes a los que pertenecen', NULL, 1, NULL, 'cilUser', true, NULL, 'menu.admin.group_users_description', 'menu.admin.group_users', NULL, '2026-11-22 11:44:05', NULL, '2026-11-22 11:44:05', NULL, NULL, false, false, false, false);
INSERT INTO menu (id, name, description, id_parent_menu, "order", url, icon, is_active, nav_order, description_translation_key, name_translation_key, created_by, created_at, updated_by, updated_at, deleted_by, deleted_at, owner_only, is_system, mobile_only, organization_only) VALUES ('3790c1b1-4dc5-4636-9dc7-919afefc76d9', 'Descansos/Feriados', 'Gestión de los feriados y los días en que no se juega', '7ea3f951-cd84-47e3-b4d4-b31cf17a26b2', 2, '/holidays', 'cilFlagAlt', true, NULL, 'menu.admin.holidays_description', 'menu.admin.holidays', NULL, '2026-11-22 11:44:04', NULL, '2026-11-22 11:44:05', NULL, NULL, false, false, false, false);
INSERT INTO menu (id, name, description, id_parent_menu, "order", url, icon, is_active, nav_order, description_translation_key, name_translation_key, created_by, created_at, updated_by, updated_at, deleted_by, deleted_at, owner_only, is_system, mobile_only, organization_only) VALUES ('dc2edf58-264f-4711-a60b-ff4b922e8fc2', 'Resultados y estadísticas', 'Partidos y resultados de solo lectura', NULL, 3, NULL, 'cilChart', true, NULL, 'menu.admin.group_results_description', 'menu.admin.group_results', NULL, '2026-11-22 11:44:05', NULL, '2026-12-11 12:23:03', NULL, NULL, false, false, true, false);
INSERT INTO menu (id, name, description, id_parent_menu, "order", url, icon, is_active, nav_order, description_translation_key, name_translation_key, created_by, created_at, updated_by, updated_at, deleted_by, deleted_at, owner_only, is_system, mobile_only, organization_only) VALUES ('4bde8ce5-e4c1-4548-8e19-57306ad3fc9f', 'Pagos y planes', 'Plan y pagos de cada organización, y activarlos o desactivarlos a mano', '6c292121-b110-496f-ad0f-4ebf6acd33d2', 3, '/billing', 'cilCreditCard', true, NULL, 'menu.admin.billing_description', 'menu.admin.billing', NULL, '2026-12-14 21:52:51', NULL, '2026-12-14 21:52:51', NULL, NULL, true, false, false, false);

-- roles_menu
INSERT INTO roles_menu (id, visible, can_read, can_creat, can_update, can_delete, id_menu, id_role, created_by, created_at, updated_by, updated_at, deleted_by, deleted_at) VALUES ('d51c7d9e-10ad-4539-a797-be4f6b6d7c3f', true, true, true, true, true, '65726b01-a10d-43e3-979d-3dc418c9cf79', '${admin_role_id}', NULL, '2026-11-22 11:44:04', NULL, '2026-11-22 11:44:04', NULL, NULL);
INSERT INTO roles_menu (id, visible, can_read, can_creat, can_update, can_delete, id_menu, id_role, created_by, created_at, updated_by, updated_at, deleted_by, deleted_at) VALUES ('85d10c7d-483a-4d01-bd85-a4fffb0b4ee7', true, true, true, true, true, 'aad9af5f-8f85-4597-b32c-d79403ee1dad', '${admin_role_id}', NULL, '2026-11-22 11:44:04', NULL, '2026-11-22 11:44:04', NULL, NULL);
INSERT INTO roles_menu (id, visible, can_read, can_creat, can_update, can_delete, id_menu, id_role, created_by, created_at, updated_by, updated_at, deleted_by, deleted_at) VALUES ('20117e66-e0e8-4565-842c-de881dcdd41f', true, true, true, true, true, '352be2af-40db-4deb-9fc1-b4d163467c67', '${admin_role_id}', NULL, '2026-11-22 11:44:04', NULL, '2026-11-22 11:44:04', NULL, NULL);
INSERT INTO roles_menu (id, visible, can_read, can_creat, can_update, can_delete, id_menu, id_role, created_by, created_at, updated_by, updated_at, deleted_by, deleted_at) VALUES ('ffaa0c1b-2564-4c99-9912-075970325853', true, true, true, true, true, '9408861a-1da8-4547-bc6b-541746d30c8e', '${admin_role_id}', NULL, '2026-11-22 11:44:04', NULL, '2026-11-22 11:44:04', NULL, NULL);
INSERT INTO roles_menu (id, visible, can_read, can_creat, can_update, can_delete, id_menu, id_role, created_by, created_at, updated_by, updated_at, deleted_by, deleted_at) VALUES ('1f159b8c-0280-449b-9cc3-8e5d43fd01d4', true, true, true, true, true, 'd7fb5388-c98e-40af-a90c-7e0e8d04a311', '${admin_role_id}', NULL, '2026-11-22 11:44:04', NULL, '2026-11-22 11:44:04', NULL, NULL);
INSERT INTO roles_menu (id, visible, can_read, can_creat, can_update, can_delete, id_menu, id_role, created_by, created_at, updated_by, updated_at, deleted_by, deleted_at) VALUES ('805061d8-ef67-4998-80e5-8a22b0d2821d', true, true, true, true, true, '272ecb5e-90eb-4849-a38b-05b0a736dd1c', '${admin_role_id}', NULL, '2026-11-22 11:44:04', NULL, '2026-11-22 11:44:04', NULL, NULL);
INSERT INTO roles_menu (id, visible, can_read, can_creat, can_update, can_delete, id_menu, id_role, created_by, created_at, updated_by, updated_at, deleted_by, deleted_at) VALUES ('45c05068-a54d-44bf-83ec-acb8dae6fb1e', true, true, true, true, true, '3790c1b1-4dc5-4636-9dc7-919afefc76d9', '${admin_role_id}', NULL, '2026-11-22 11:44:04', NULL, '2026-11-22 11:44:04', NULL, NULL);
INSERT INTO roles_menu (id, visible, can_read, can_creat, can_update, can_delete, id_menu, id_role, created_by, created_at, updated_by, updated_at, deleted_by, deleted_at) VALUES ('9f59603f-9dcd-4a6c-a7c3-85b7919f052a', true, true, true, true, true, '5c9f9a9a-9807-466a-bb12-7f89aab2f820', '${admin_role_id}', NULL, '2026-11-22 11:44:05', NULL, '2026-11-22 11:44:05', NULL, NULL);
INSERT INTO roles_menu (id, visible, can_read, can_creat, can_update, can_delete, id_menu, id_role, created_by, created_at, updated_by, updated_at, deleted_by, deleted_at) VALUES ('56dd9f6c-5885-454a-8c2d-2660e9e2fc5d', true, true, true, true, true, '65726b01-a10d-43e3-979d-3dc418c9cf79', '${owner_role_id}', NULL, '2026-11-22 11:44:05', NULL, '2026-11-22 11:44:05', NULL, NULL);
INSERT INTO roles_menu (id, visible, can_read, can_creat, can_update, can_delete, id_menu, id_role, created_by, created_at, updated_by, updated_at, deleted_by, deleted_at) VALUES ('a69238f4-aee6-4b9b-b26d-95d8201860e5', true, true, true, true, true, 'aad9af5f-8f85-4597-b32c-d79403ee1dad', '${owner_role_id}', NULL, '2026-11-22 11:44:05', NULL, '2026-11-22 11:44:05', NULL, NULL);
INSERT INTO roles_menu (id, visible, can_read, can_creat, can_update, can_delete, id_menu, id_role, created_by, created_at, updated_by, updated_at, deleted_by, deleted_at) VALUES ('ff160077-69bb-42b2-ae6a-ece9e0a86333', true, true, true, true, true, '352be2af-40db-4deb-9fc1-b4d163467c67', '${owner_role_id}', NULL, '2026-11-22 11:44:05', NULL, '2026-11-22 11:44:05', NULL, NULL);
INSERT INTO roles_menu (id, visible, can_read, can_creat, can_update, can_delete, id_menu, id_role, created_by, created_at, updated_by, updated_at, deleted_by, deleted_at) VALUES ('bc6e5141-7cdf-4276-b753-082eee818cc4', true, true, true, true, true, '9408861a-1da8-4547-bc6b-541746d30c8e', '${owner_role_id}', NULL, '2026-11-22 11:44:05', NULL, '2026-11-22 11:44:05', NULL, NULL);
INSERT INTO roles_menu (id, visible, can_read, can_creat, can_update, can_delete, id_menu, id_role, created_by, created_at, updated_by, updated_at, deleted_by, deleted_at) VALUES ('fc151c08-b4bc-4648-bdf9-3ce05fcd7c57', true, true, true, true, true, 'd7fb5388-c98e-40af-a90c-7e0e8d04a311', '${owner_role_id}', NULL, '2026-11-22 11:44:05', NULL, '2026-11-22 11:44:05', NULL, NULL);
INSERT INTO roles_menu (id, visible, can_read, can_creat, can_update, can_delete, id_menu, id_role, created_by, created_at, updated_by, updated_at, deleted_by, deleted_at) VALUES ('d19fe9bd-8ea8-4703-b542-8186ad7cf6c7', true, true, true, true, true, '272ecb5e-90eb-4849-a38b-05b0a736dd1c', '${owner_role_id}', NULL, '2026-11-22 11:44:05', NULL, '2026-11-22 11:44:05', NULL, NULL);
INSERT INTO roles_menu (id, visible, can_read, can_creat, can_update, can_delete, id_menu, id_role, created_by, created_at, updated_by, updated_at, deleted_by, deleted_at) VALUES ('24623ce2-4f64-4bc8-8dc5-553ca0f837b4', true, true, true, true, true, '3790c1b1-4dc5-4636-9dc7-919afefc76d9', '${owner_role_id}', NULL, '2026-11-22 11:44:05', NULL, '2026-11-22 11:44:05', NULL, NULL);
INSERT INTO roles_menu (id, visible, can_read, can_creat, can_update, can_delete, id_menu, id_role, created_by, created_at, updated_by, updated_at, deleted_by, deleted_at) VALUES ('d9e6e7cb-696b-433c-82b3-76adfd0ef2cd', true, true, true, true, true, '5c9f9a9a-9807-466a-bb12-7f89aab2f820', '${owner_role_id}', NULL, '2026-11-22 11:44:05', NULL, '2026-11-22 11:44:05', NULL, NULL);
INSERT INTO roles_menu (id, visible, can_read, can_creat, can_update, can_delete, id_menu, id_role, created_by, created_at, updated_by, updated_at, deleted_by, deleted_at) VALUES ('fd6f5ebb-05da-48eb-a0db-1a017c44a129', true, true, true, true, true, '5cd3be7b-d492-47b8-9a12-ec47b1baaf99', '${owner_role_id}', NULL, '2026-11-22 11:44:05', NULL, '2026-11-22 11:44:05', NULL, NULL);
INSERT INTO roles_menu (id, visible, can_read, can_creat, can_update, can_delete, id_menu, id_role, created_by, created_at, updated_by, updated_at, deleted_by, deleted_at) VALUES ('fcd3fbc4-dcf6-4189-8f5e-2bc20b15db8a', true, true, true, true, true, 'f7732969-acc1-4e9a-96b6-d18ffc1f2392', '${owner_role_id}', NULL, '2026-11-22 11:44:05', NULL, '2026-11-22 11:44:05', NULL, NULL);
INSERT INTO roles_menu (id, visible, can_read, can_creat, can_update, can_delete, id_menu, id_role, created_by, created_at, updated_by, updated_at, deleted_by, deleted_at) VALUES ('3e533279-d9d9-486a-93f2-89b6676ca919', true, true, true, true, true, '889dc414-3d5c-4231-98a4-eaab0d2370a1', '${owner_role_id}', NULL, '2026-11-22 11:44:05', NULL, '2026-11-22 11:44:05', NULL, NULL);
INSERT INTO roles_menu (id, visible, can_read, can_creat, can_update, can_delete, id_menu, id_role, created_by, created_at, updated_by, updated_at, deleted_by, deleted_at) VALUES ('00ead568-f729-47e5-a3b2-fc8063987988', true, true, false, false, false, '352be2af-40db-4deb-9fc1-b4d163467c67', '${mobile_user_role_id}', NULL, '2026-11-22 11:44:05', NULL, '2026-11-22 11:44:05', NULL, NULL);
INSERT INTO roles_menu (id, visible, can_read, can_creat, can_update, can_delete, id_menu, id_role, created_by, created_at, updated_by, updated_at, deleted_by, deleted_at) VALUES ('0d446e59-f79f-4915-9547-6d5c75903ddf', true, true, false, false, false, 'd7fb5388-c98e-40af-a90c-7e0e8d04a311', '${mobile_user_role_id}', NULL, '2026-11-22 11:44:05', NULL, '2026-11-22 11:44:05', NULL, NULL);
INSERT INTO roles_menu (id, visible, can_read, can_creat, can_update, can_delete, id_menu, id_role, created_by, created_at, updated_by, updated_at, deleted_by, deleted_at) VALUES ('f27396f4-4d65-4cda-97cd-d90f33d0f459', true, true, false, false, false, 'd67b05aa-55c5-4dda-b3f2-fbbc41c6f788', '${mobile_user_role_id}', NULL, '2026-11-22 11:44:05', NULL, '2026-11-22 11:44:05', NULL, NULL);
INSERT INTO roles_menu (id, visible, can_read, can_creat, can_update, can_delete, id_menu, id_role, created_by, created_at, updated_by, updated_at, deleted_by, deleted_at) VALUES ('68a5d7af-a1d7-477b-9475-a46a630aca4e', true, true, false, false, false, '6482a339-c012-4c77-89f8-39b7906bfaf4', '${mobile_user_role_id}', NULL, '2026-11-22 11:44:05', NULL, '2026-11-22 11:44:05', NULL, NULL);
INSERT INTO roles_menu (id, visible, can_read, can_creat, can_update, can_delete, id_menu, id_role, created_by, created_at, updated_by, updated_at, deleted_by, deleted_at) VALUES ('82d36d8b-9003-409b-a6ec-7273c317779f', true, true, false, false, false, '0b046d36-20f9-4bb0-82bd-703dfceaf3a7', '${mobile_user_role_id}', NULL, '2026-11-22 11:44:05', NULL, '2026-11-22 11:44:05', NULL, NULL);
INSERT INTO roles_menu (id, visible, can_read, can_creat, can_update, can_delete, id_menu, id_role, created_by, created_at, updated_by, updated_at, deleted_by, deleted_at) VALUES ('cd7c3c2c-b21d-4a7f-9bd8-ff4e2077860f', true, true, false, false, false, '6482a339-c012-4c77-89f8-39b7906bfaf4', '${admin_role_id}', NULL, '2026-11-22 11:44:05', NULL, '2026-11-22 11:44:05', NULL, NULL);
INSERT INTO roles_menu (id, visible, can_read, can_creat, can_update, can_delete, id_menu, id_role, created_by, created_at, updated_by, updated_at, deleted_by, deleted_at) VALUES ('67a45b00-7021-4707-9ce2-6181c4ec7ae2', true, true, false, false, false, '6482a339-c012-4c77-89f8-39b7906bfaf4', '${owner_role_id}', NULL, '2026-11-22 11:44:05', NULL, '2026-11-22 11:44:05', NULL, NULL);
INSERT INTO roles_menu (id, visible, can_read, can_creat, can_update, can_delete, id_menu, id_role, created_by, created_at, updated_by, updated_at, deleted_by, deleted_at) VALUES ('5d970883-df6d-4aba-9148-7fdd0abd10e9', true, true, false, false, false, '5c9f9a9a-9807-466a-bb12-7f89aab2f820', '${mobile_user_role_id}', NULL, '2026-11-22 11:44:06', NULL, '2026-11-22 11:44:06', NULL, NULL);
INSERT INTO roles_menu (id, visible, can_read, can_creat, can_update, can_delete, id_menu, id_role, created_by, created_at, updated_by, updated_at, deleted_by, deleted_at) VALUES ('3cff3a2c-a30e-4935-b159-250e0c98786a', true, true, true, true, true, 'c6d39f8d-f221-49f1-9835-2d78fa6cca21', '${owner_role_id}', NULL, '2026-11-22 11:44:06', NULL, '2026-11-22 11:44:06', NULL, NULL);
INSERT INTO roles_menu (id, visible, can_read, can_creat, can_update, can_delete, id_menu, id_role, created_by, created_at, updated_by, updated_at, deleted_by, deleted_at) VALUES ('4d088f2c-1f29-4532-932d-284ce5a9cde1', true, true, true, true, true, 'f5daea00-3612-429e-833a-c1a5e7e7125d', '${owner_role_id}', NULL, '2026-11-22 11:44:06', NULL, '2026-11-22 11:44:06', NULL, NULL);
INSERT INTO roles_menu (id, visible, can_read, can_creat, can_update, can_delete, id_menu, id_role, created_by, created_at, updated_by, updated_at, deleted_by, deleted_at) VALUES ('a69734b5-bd61-4684-9778-601cfb971838', true, true, true, true, true, '4982aba3-9b01-4627-b90f-f3dc64caa7c6', '${admin_role_id}', NULL, '2026-11-22 11:44:06', NULL, '2026-11-22 11:44:06', NULL, NULL);
INSERT INTO roles_menu (id, visible, can_read, can_creat, can_update, can_delete, id_menu, id_role, created_by, created_at, updated_by, updated_at, deleted_by, deleted_at) VALUES ('75711b7c-8e0f-41a2-86cd-087bab396e15', true, true, true, true, true, '4982aba3-9b01-4627-b90f-f3dc64caa7c6', '${owner_role_id}', NULL, '2026-11-22 11:44:06', NULL, '2026-11-22 11:44:06', NULL, NULL);
INSERT INTO roles_menu (id, visible, can_read, can_creat, can_update, can_delete, id_menu, id_role, created_by, created_at, updated_by, updated_at, deleted_by, deleted_at) VALUES ('e577342a-a28e-4945-b052-1508e08b6cdb', true, true, true, true, true, 'e768e6e3-4c46-4785-ad92-9cfe3984b3cd', '${admin_role_id}', NULL, '2026-11-22 11:44:06', NULL, '2026-11-22 11:44:06', NULL, NULL);
INSERT INTO roles_menu (id, visible, can_read, can_creat, can_update, can_delete, id_menu, id_role, created_by, created_at, updated_by, updated_at, deleted_by, deleted_at) VALUES ('21c6ca84-f0b5-4b5c-982f-db66e8961ac0', true, true, true, true, true, 'e768e6e3-4c46-4785-ad92-9cfe3984b3cd', '${owner_role_id}', NULL, '2026-11-22 11:44:06', NULL, '2026-11-22 11:44:06', NULL, NULL);
INSERT INTO roles_menu (id, visible, can_read, can_creat, can_update, can_delete, id_menu, id_role, created_by, created_at, updated_by, updated_at, deleted_by, deleted_at) VALUES ('a67e0b34-9140-4640-90c2-6540e7f9f2ce', true, true, true, true, true, 'f5daea00-3612-429e-833a-c1a5e7e7125d', '${admin_role_id}', NULL, '2026-11-22 11:44:06', NULL, '2026-11-22 11:44:06', NULL, NULL);
INSERT INTO roles_menu (id, visible, can_read, can_creat, can_update, can_delete, id_menu, id_role, created_by, created_at, updated_by, updated_at, deleted_by, deleted_at) VALUES ('14208a1d-6120-4918-bf6a-8018f2f47f8e', true, true, false, false, false, '352be2af-40db-4deb-9fc1-b4d163467c67', '${team_manager_role_id}', NULL, '2026-11-22 11:44:06', NULL, '2026-11-22 11:44:06', NULL, NULL);
INSERT INTO roles_menu (id, visible, can_read, can_creat, can_update, can_delete, id_menu, id_role, created_by, created_at, updated_by, updated_at, deleted_by, deleted_at) VALUES ('d618493f-8f3b-4d71-b5f2-7904fb31c51f', true, true, false, false, false, 'd7fb5388-c98e-40af-a90c-7e0e8d04a311', '${team_manager_role_id}', NULL, '2026-11-22 11:44:06', NULL, '2026-11-22 11:44:06', NULL, NULL);
INSERT INTO roles_menu (id, visible, can_read, can_creat, can_update, can_delete, id_menu, id_role, created_by, created_at, updated_by, updated_at, deleted_by, deleted_at) VALUES ('589e1a11-991f-499b-aa3a-c23cc03a4f6f', true, true, false, false, false, 'd67b05aa-55c5-4dda-b3f2-fbbc41c6f788', '${team_manager_role_id}', NULL, '2026-11-22 11:44:06', NULL, '2026-11-22 11:44:06', NULL, NULL);
INSERT INTO roles_menu (id, visible, can_read, can_creat, can_update, can_delete, id_menu, id_role, created_by, created_at, updated_by, updated_at, deleted_by, deleted_at) VALUES ('7a7c9884-4daa-49d6-ad9a-edbc395c9c5e', true, true, false, false, false, '6482a339-c012-4c77-89f8-39b7906bfaf4', '${team_manager_role_id}', NULL, '2026-11-22 11:44:06', NULL, '2026-11-22 11:44:06', NULL, NULL);
INSERT INTO roles_menu (id, visible, can_read, can_creat, can_update, can_delete, id_menu, id_role, created_by, created_at, updated_by, updated_at, deleted_by, deleted_at) VALUES ('1e13b296-2fba-49b5-a2c7-a9660413cf6b', true, true, false, false, false, '0b046d36-20f9-4bb0-82bd-703dfceaf3a7', '${team_manager_role_id}', NULL, '2026-11-22 11:44:06', NULL, '2026-11-22 11:44:06', NULL, NULL);
INSERT INTO roles_menu (id, visible, can_read, can_creat, can_update, can_delete, id_menu, id_role, created_by, created_at, updated_by, updated_at, deleted_by, deleted_at) VALUES ('053d681a-81c2-499d-9b3e-bb5bda1f6636', true, true, false, false, false, '5c9f9a9a-9807-466a-bb12-7f89aab2f820', '${team_manager_role_id}', NULL, '2026-11-22 11:44:06', NULL, '2026-11-22 11:44:06', NULL, NULL);
INSERT INTO roles_menu (id, visible, can_read, can_creat, can_update, can_delete, id_menu, id_role, created_by, created_at, updated_by, updated_at, deleted_by, deleted_at) VALUES ('94981002-a180-4b1b-a0f2-13f891f5bead', true, true, true, true, true, '4bde8ce5-e4c1-4548-8e19-57306ad3fc9f', '${owner_role_id}', NULL, '2026-12-14 21:52:51', NULL, '2026-12-14 21:52:51', NULL, NULL);
INSERT INTO roles_menu (id, visible, can_read, can_creat, can_update, can_delete, id_menu, id_role, created_by, created_at, updated_by, updated_at, deleted_by, deleted_at) VALUES ('8a600494-5e0e-42bd-b526-1f916648acd0', true, true, true, true, true, '722882ca-6b5b-400d-9dcb-28ed76b55b83', '${admin_role_id}', NULL, '2026-12-14 21:52:51', NULL, '2026-12-14 21:52:51', NULL, NULL);

-- events_formats
INSERT INTO events_formats (id, name, description, structure, round_trip, points_for_win, points_for_draw, points_for_loss, tiebreakers, swiss_rounds, group_count, teams_advancing_per_group, playoff_teams, knockout_round_trip, third_place_match, grand_final_reset, description_translation_key, name_translation_key, created_by, created_at, updated_by, updated_at, deleted_by, deleted_at, organization_id) VALUES ('8fb51a76-b055-4beb-a8b4-965162658373', 'Liga (solo ida) + playoffs (ida y vuelta)', 'Todos los equipos se enfrentan una sola vez y los 4 mejores pasan a playoffs, que se juegan a ida y vuelta.', 'LEAGUE_KNOCKOUT', false, 3, 1, 0, 'GOAL_DIFFERENCE,GOALS_FOR', NULL, NULL, NULL, 4, true, false, NULL, NULL, NULL, NULL, '2026-11-22 11:44:04', NULL, '2026-11-22 11:44:04', NULL, NULL, NULL);
INSERT INTO events_formats (id, name, description, structure, round_trip, points_for_win, points_for_draw, points_for_loss, tiebreakers, swiss_rounds, group_count, teams_advancing_per_group, playoff_teams, knockout_round_trip, third_place_match, grand_final_reset, description_translation_key, name_translation_key, created_by, created_at, updated_by, updated_at, deleted_by, deleted_at, organization_id) VALUES ('f435612d-ce1e-44cc-be71-f3b5a45e6078', 'Doble eliminación - ida y vuelta + final con revancha', 'Un equipo queda eliminado al perder dos veces: quien pierde la primera pasa a la llave de perdedores. Cada cruce se juega a ida y vuelta; si gana la final quien llegó por la llave de perdedores, se juega una revancha.', 'DOUBLE_ELIMINATION', NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, true, NULL, true, NULL, NULL, NULL, '2026-11-22 11:44:04', NULL, '2026-11-22 11:44:04', NULL, NULL, NULL);
INSERT INTO events_formats (id, name, description, structure, round_trip, points_for_win, points_for_draw, points_for_loss, tiebreakers, swiss_rounds, group_count, teams_advancing_per_group, playoff_teams, knockout_round_trip, third_place_match, grand_final_reset, description_translation_key, name_translation_key, created_by, created_at, updated_by, updated_at, deleted_by, deleted_at, organization_id) VALUES ('e0aac69e-fc0a-4a11-bc4a-ef375b5ff1c6', 'Sistema suizo', 'Los equipos juegan 5 rondas; en cada una se enfrentan equipos con puntos parecidos, sin repetir cruces, y gana quien más puntos suma.', 'SWISS', NULL, 3, 1, 0, 'OPPONENTS_POINTS,GOAL_DIFFERENCE,GOALS_FOR', 5, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, '2026-11-22 11:44:04', NULL, '2026-11-22 11:44:04', NULL, NULL, NULL);
INSERT INTO events_formats (id, name, description, structure, round_trip, points_for_win, points_for_draw, points_for_loss, tiebreakers, swiss_rounds, group_count, teams_advancing_per_group, playoff_teams, knockout_round_trip, third_place_match, grand_final_reset, description_translation_key, name_translation_key, created_by, created_at, updated_by, updated_at, deleted_by, deleted_at, organization_id) VALUES ('06ea9ae1-0bf1-4467-b938-b3843962f8c1', 'Sistema suizo + playoffs (ida y vuelta) + tercer puesto', 'Los equipos juegan 5 rondas suizas y los 4 mejores pasan a playoffs, que se juegan a ida y vuelta, con partido por el tercer puesto.', 'SWISS_KNOCKOUT', NULL, 3, 1, 0, 'OPPONENTS_POINTS,GOAL_DIFFERENCE,GOALS_FOR', 5, NULL, NULL, 4, true, true, NULL, NULL, NULL, NULL, '2026-11-22 11:44:04', NULL, '2026-11-22 11:44:04', NULL, NULL, NULL);
INSERT INTO events_formats (id, name, description, structure, round_trip, points_for_win, points_for_draw, points_for_loss, tiebreakers, swiss_rounds, group_count, teams_advancing_per_group, playoff_teams, knockout_round_trip, third_place_match, grand_final_reset, description_translation_key, name_translation_key, created_by, created_at, updated_by, updated_at, deleted_by, deleted_at, organization_id) VALUES ('4b75ad60-69b0-4044-a8bd-2467a3105047', 'Grupos (solo ida) + eliminatoria (partido único)', 'Fase de grupos (4 grupos, clasifican 2 por grupo) donde cada pareja de equipos se enfrenta una sola vez; luego eliminatoria a partido único.', 'GROUPS_KNOCKOUT', false, 3, 1, 0, 'GOAL_DIFFERENCE,GOALS_FOR', NULL, 4, 2, NULL, false, false, NULL, NULL, NULL, NULL, '2026-11-22 11:44:04', NULL, '2026-11-22 11:44:04', NULL, NULL, NULL);
INSERT INTO events_formats (id, name, description, structure, round_trip, points_for_win, points_for_draw, points_for_loss, tiebreakers, swiss_rounds, group_count, teams_advancing_per_group, playoff_teams, knockout_round_trip, third_place_match, grand_final_reset, description_translation_key, name_translation_key, created_by, created_at, updated_by, updated_at, deleted_by, deleted_at, organization_id) VALUES ('7189e1b8-be61-4f3d-924d-cb6990c4ad4b', 'Liga (solo ida) + playoffs (partido único)', 'Todos los equipos se enfrentan una sola vez y los 4 mejores pasan a playoffs, que se juegan a partido único.', 'LEAGUE_KNOCKOUT', false, 3, 1, 0, 'GOAL_DIFFERENCE,GOALS_FOR', NULL, NULL, NULL, 4, false, false, NULL, NULL, NULL, NULL, '2026-11-22 11:44:04', NULL, '2026-11-22 11:44:04', NULL, NULL, NULL);
INSERT INTO events_formats (id, name, description, structure, round_trip, points_for_win, points_for_draw, points_for_loss, tiebreakers, swiss_rounds, group_count, teams_advancing_per_group, playoff_teams, knockout_round_trip, third_place_match, grand_final_reset, description_translation_key, name_translation_key, created_by, created_at, updated_by, updated_at, deleted_by, deleted_at, organization_id) VALUES ('ea866097-e25a-40fa-a4e5-ae1ea3094510', 'Liga (ida y vuelta) + playoffs (partido único) + tercer puesto', 'Todos los equipos se enfrentan dos veces, una como local y otra como visitante y los 4 mejores pasan a playoffs, que se juegan a partido único, con partido por el tercer puesto.', 'LEAGUE_KNOCKOUT', true, 3, 1, 0, 'GOAL_DIFFERENCE,GOALS_FOR', NULL, NULL, NULL, 4, false, true, NULL, NULL, NULL, NULL, '2026-11-22 11:44:04', NULL, '2026-11-22 11:44:04', NULL, NULL, NULL);
INSERT INTO events_formats (id, name, description, structure, round_trip, points_for_win, points_for_draw, points_for_loss, tiebreakers, swiss_rounds, group_count, teams_advancing_per_group, playoff_teams, knockout_round_trip, third_place_match, grand_final_reset, description_translation_key, name_translation_key, created_by, created_at, updated_by, updated_at, deleted_by, deleted_at, organization_id) VALUES ('b1a6be34-fd18-4a03-b28c-9707cc47dd03', 'Grupos (ida y vuelta) + eliminatoria (ida y vuelta) + tercer puesto', 'Fase de grupos (4 grupos, clasifican 2 por grupo) donde cada pareja de equipos se enfrenta dos veces, una como local y otra como visitante; luego eliminatoria a ida y vuelta, con partido por el tercer puesto.', 'GROUPS_KNOCKOUT', true, 3, 1, 0, 'GOAL_DIFFERENCE,GOALS_FOR', NULL, 4, 2, NULL, true, true, NULL, NULL, NULL, NULL, '2026-11-22 11:44:04', NULL, '2026-11-22 11:44:04', NULL, NULL, NULL);
INSERT INTO events_formats (id, name, description, structure, round_trip, points_for_win, points_for_draw, points_for_loss, tiebreakers, swiss_rounds, group_count, teams_advancing_per_group, playoff_teams, knockout_round_trip, third_place_match, grand_final_reset, description_translation_key, name_translation_key, created_by, created_at, updated_by, updated_at, deleted_by, deleted_at, organization_id) VALUES ('58c0e9b4-e93b-4f5d-abde-c844c25bb6ca', 'Liga (ida y vuelta) + playoffs (partido único)', 'Todos los equipos se enfrentan dos veces, una como local y otra como visitante y los 4 mejores pasan a playoffs, que se juegan a partido único.', 'LEAGUE_KNOCKOUT', true, 3, 1, 0, 'GOAL_DIFFERENCE,GOALS_FOR', NULL, NULL, NULL, 4, false, false, NULL, NULL, NULL, NULL, '2026-11-22 11:44:04', NULL, '2026-11-22 11:44:04', NULL, NULL, NULL);
INSERT INTO events_formats (id, name, description, structure, round_trip, points_for_win, points_for_draw, points_for_loss, tiebreakers, swiss_rounds, group_count, teams_advancing_per_group, playoff_teams, knockout_round_trip, third_place_match, grand_final_reset, description_translation_key, name_translation_key, created_by, created_at, updated_by, updated_at, deleted_by, deleted_at, organization_id) VALUES ('25f75237-3daf-4966-8ffa-bcbd11aaea28', 'Grupos (ida y vuelta) + eliminatoria (partido único) + tercer puesto', 'Fase de grupos (4 grupos, clasifican 2 por grupo) donde cada pareja de equipos se enfrenta dos veces, una como local y otra como visitante; luego eliminatoria a partido único, con partido por el tercer puesto.', 'GROUPS_KNOCKOUT', true, 3, 1, 0, 'GOAL_DIFFERENCE,GOALS_FOR', NULL, 4, 2, NULL, false, true, NULL, NULL, NULL, NULL, '2026-11-22 11:44:04', NULL, '2026-11-22 11:44:04', NULL, NULL, NULL);
INSERT INTO events_formats (id, name, description, structure, round_trip, points_for_win, points_for_draw, points_for_loss, tiebreakers, swiss_rounds, group_count, teams_advancing_per_group, playoff_teams, knockout_round_trip, third_place_match, grand_final_reset, description_translation_key, name_translation_key, created_by, created_at, updated_by, updated_at, deleted_by, deleted_at, organization_id) VALUES ('1cb703aa-54fb-4231-b12c-054d42eda103', 'Eliminación directa - ida y vuelta + tercer puesto', 'Quien pierde queda eliminado y los ganadores avanzan de ronda hasta la final. Cada cruce se juega a ida y vuelta, con partido por el tercer puesto.', 'KNOCKOUT', NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, true, true, NULL, NULL, NULL, NULL, '2026-11-22 11:44:04', NULL, '2026-11-22 11:44:04', NULL, NULL, NULL);
INSERT INTO events_formats (id, name, description, structure, round_trip, points_for_win, points_for_draw, points_for_loss, tiebreakers, swiss_rounds, group_count, teams_advancing_per_group, playoff_teams, knockout_round_trip, third_place_match, grand_final_reset, description_translation_key, name_translation_key, created_by, created_at, updated_by, updated_at, deleted_by, deleted_at, organization_id) VALUES ('3e8555ab-07a0-4278-a882-c6c677a85a0f', 'Grupos (ida y vuelta) + eliminatoria (partido único)', 'Fase de grupos (4 grupos, clasifican 2 por grupo) donde cada pareja de equipos se enfrenta dos veces, una como local y otra como visitante; luego eliminatoria a partido único.', 'GROUPS_KNOCKOUT', true, 3, 1, 0, 'GOAL_DIFFERENCE,GOALS_FOR', NULL, 4, 2, NULL, false, false, NULL, NULL, NULL, NULL, '2026-11-22 11:44:04', NULL, '2026-11-22 11:44:04', NULL, NULL, NULL);
INSERT INTO events_formats (id, name, description, structure, round_trip, points_for_win, points_for_draw, points_for_loss, tiebreakers, swiss_rounds, group_count, teams_advancing_per_group, playoff_teams, knockout_round_trip, third_place_match, grand_final_reset, description_translation_key, name_translation_key, created_by, created_at, updated_by, updated_at, deleted_by, deleted_at, organization_id) VALUES ('822b00c0-e924-4789-8182-51fe6a8574d2', 'Doble eliminación - ida y vuelta', 'Un equipo queda eliminado al perder dos veces: quien pierde la primera pasa a la llave de perdedores. Cada cruce se juega a ida y vuelta; la final se juega una sola vez.', 'DOUBLE_ELIMINATION', NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, true, NULL, false, NULL, NULL, NULL, '2026-11-22 11:44:04', NULL, '2026-11-22 11:44:04', NULL, NULL, NULL);
INSERT INTO events_formats (id, name, description, structure, round_trip, points_for_win, points_for_draw, points_for_loss, tiebreakers, swiss_rounds, group_count, teams_advancing_per_group, playoff_teams, knockout_round_trip, third_place_match, grand_final_reset, description_translation_key, name_translation_key, created_by, created_at, updated_by, updated_at, deleted_by, deleted_at, organization_id) VALUES ('ec404def-9c05-4c6a-aba6-136f434e6ce3', 'Liga (solo ida) + playoffs (ida y vuelta) + tercer puesto', 'Todos los equipos se enfrentan una sola vez y los 4 mejores pasan a playoffs, que se juegan a ida y vuelta, con partido por el tercer puesto.', 'LEAGUE_KNOCKOUT', false, 3, 1, 0, 'GOAL_DIFFERENCE,GOALS_FOR', NULL, NULL, NULL, 4, true, true, NULL, NULL, NULL, NULL, '2026-11-22 11:44:04', NULL, '2026-11-22 11:44:04', NULL, NULL, NULL);
INSERT INTO events_formats (id, name, description, structure, round_trip, points_for_win, points_for_draw, points_for_loss, tiebreakers, swiss_rounds, group_count, teams_advancing_per_group, playoff_teams, knockout_round_trip, third_place_match, grand_final_reset, description_translation_key, name_translation_key, created_by, created_at, updated_by, updated_at, deleted_by, deleted_at, organization_id) VALUES ('518cd4b0-2eb2-4061-ba43-a65015ea23c7', 'Liga - ida y vuelta', 'Todos los equipos se enfrentan dos veces, una como local y otra como visitante y gana quien más puntos suma.', 'ROUND_ROBIN', true, 3, 1, 0, 'GOAL_DIFFERENCE,GOALS_FOR', NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, '2026-11-22 11:44:04', NULL, '2026-11-22 11:44:04', NULL, NULL, NULL);
INSERT INTO events_formats (id, name, description, structure, round_trip, points_for_win, points_for_draw, points_for_loss, tiebreakers, swiss_rounds, group_count, teams_advancing_per_group, playoff_teams, knockout_round_trip, third_place_match, grand_final_reset, description_translation_key, name_translation_key, created_by, created_at, updated_by, updated_at, deleted_by, deleted_at, organization_id) VALUES ('392b4032-50b8-45a6-8a32-091c87fe5cc7', 'Sistema suizo + playoffs (partido único) + tercer puesto', 'Los equipos juegan 5 rondas suizas y los 4 mejores pasan a playoffs, que se juegan a partido único, con partido por el tercer puesto.', 'SWISS_KNOCKOUT', NULL, 3, 1, 0, 'OPPONENTS_POINTS,GOAL_DIFFERENCE,GOALS_FOR', 5, NULL, NULL, 4, false, true, NULL, NULL, NULL, NULL, '2026-11-22 11:44:04', NULL, '2026-11-22 11:44:04', NULL, NULL, NULL);
INSERT INTO events_formats (id, name, description, structure, round_trip, points_for_win, points_for_draw, points_for_loss, tiebreakers, swiss_rounds, group_count, teams_advancing_per_group, playoff_teams, knockout_round_trip, third_place_match, grand_final_reset, description_translation_key, name_translation_key, created_by, created_at, updated_by, updated_at, deleted_by, deleted_at, organization_id) VALUES ('510601a3-f3eb-4620-bec0-602af81acb23', 'Liga (ida y vuelta) + playoffs (ida y vuelta) + tercer puesto', 'Todos los equipos se enfrentan dos veces, una como local y otra como visitante y los 4 mejores pasan a playoffs, que se juegan a ida y vuelta, con partido por el tercer puesto.', 'LEAGUE_KNOCKOUT', true, 3, 1, 0, 'GOAL_DIFFERENCE,GOALS_FOR', NULL, NULL, NULL, 4, true, true, NULL, NULL, NULL, NULL, '2026-11-22 11:44:04', NULL, '2026-11-22 11:44:04', NULL, NULL, NULL);
INSERT INTO events_formats (id, name, description, structure, round_trip, points_for_win, points_for_draw, points_for_loss, tiebreakers, swiss_rounds, group_count, teams_advancing_per_group, playoff_teams, knockout_round_trip, third_place_match, grand_final_reset, description_translation_key, name_translation_key, created_by, created_at, updated_by, updated_at, deleted_by, deleted_at, organization_id) VALUES ('dc22db48-cbae-47e7-878f-b7ff8d28915c', 'Eliminación directa - partido único', 'Quien pierde queda eliminado y los ganadores avanzan de ronda hasta la final. Cada cruce se juega a partido único.', 'KNOCKOUT', NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, false, false, NULL, NULL, NULL, NULL, '2026-11-22 11:44:04', NULL, '2026-11-22 11:44:04', NULL, NULL, NULL);
INSERT INTO events_formats (id, name, description, structure, round_trip, points_for_win, points_for_draw, points_for_loss, tiebreakers, swiss_rounds, group_count, teams_advancing_per_group, playoff_teams, knockout_round_trip, third_place_match, grand_final_reset, description_translation_key, name_translation_key, created_by, created_at, updated_by, updated_at, deleted_by, deleted_at, organization_id) VALUES ('7967c1ea-a2fd-4041-aaab-dbbb7cbc2511', 'Doble eliminación - partido único + final con revancha', 'Un equipo queda eliminado al perder dos veces: quien pierde la primera pasa a la llave de perdedores. Cada cruce se juega a partido único; si gana la final quien llegó por la llave de perdedores, se juega una revancha.', 'DOUBLE_ELIMINATION', NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, false, NULL, true, NULL, NULL, NULL, '2026-11-22 11:44:04', NULL, '2026-11-22 11:44:04', NULL, NULL, NULL);
INSERT INTO events_formats (id, name, description, structure, round_trip, points_for_win, points_for_draw, points_for_loss, tiebreakers, swiss_rounds, group_count, teams_advancing_per_group, playoff_teams, knockout_round_trip, third_place_match, grand_final_reset, description_translation_key, name_translation_key, created_by, created_at, updated_by, updated_at, deleted_by, deleted_at, organization_id) VALUES ('bf34f728-3022-4868-bdb3-3607c3d29378', 'Liga (ida y vuelta) + playoffs (ida y vuelta)', 'Todos los equipos se enfrentan dos veces, una como local y otra como visitante y los 4 mejores pasan a playoffs, que se juegan a ida y vuelta.', 'LEAGUE_KNOCKOUT', true, 3, 1, 0, 'GOAL_DIFFERENCE,GOALS_FOR', NULL, NULL, NULL, 4, true, false, NULL, NULL, NULL, NULL, '2026-11-22 11:44:04', NULL, '2026-11-22 11:44:04', NULL, NULL, NULL);
INSERT INTO events_formats (id, name, description, structure, round_trip, points_for_win, points_for_draw, points_for_loss, tiebreakers, swiss_rounds, group_count, teams_advancing_per_group, playoff_teams, knockout_round_trip, third_place_match, grand_final_reset, description_translation_key, name_translation_key, created_by, created_at, updated_by, updated_at, deleted_by, deleted_at, organization_id) VALUES ('aa95468f-8225-4cdd-8984-c20a4f4ac31c', 'Sistema suizo + playoffs (partido único)', 'Los equipos juegan 5 rondas suizas y los 4 mejores pasan a playoffs, que se juegan a partido único.', 'SWISS_KNOCKOUT', NULL, 3, 1, 0, 'OPPONENTS_POINTS,GOAL_DIFFERENCE,GOALS_FOR', 5, NULL, NULL, 4, false, false, NULL, NULL, NULL, NULL, '2026-11-22 11:44:04', NULL, '2026-11-22 11:44:04', NULL, NULL, NULL);
INSERT INTO events_formats (id, name, description, structure, round_trip, points_for_win, points_for_draw, points_for_loss, tiebreakers, swiss_rounds, group_count, teams_advancing_per_group, playoff_teams, knockout_round_trip, third_place_match, grand_final_reset, description_translation_key, name_translation_key, created_by, created_at, updated_by, updated_at, deleted_by, deleted_at, organization_id) VALUES ('8b1a9599-2e4f-415a-b372-51ce5540dfd5', 'Grupos (solo ida) + eliminatoria (partido único) + tercer puesto', 'Fase de grupos (4 grupos, clasifican 2 por grupo) donde cada pareja de equipos se enfrenta una sola vez; luego eliminatoria a partido único, con partido por el tercer puesto.', 'GROUPS_KNOCKOUT', false, 3, 1, 0, 'GOAL_DIFFERENCE,GOALS_FOR', NULL, 4, 2, NULL, false, true, NULL, NULL, NULL, NULL, '2026-11-22 11:44:04', NULL, '2026-11-22 11:44:04', NULL, NULL, NULL);
INSERT INTO events_formats (id, name, description, structure, round_trip, points_for_win, points_for_draw, points_for_loss, tiebreakers, swiss_rounds, group_count, teams_advancing_per_group, playoff_teams, knockout_round_trip, third_place_match, grand_final_reset, description_translation_key, name_translation_key, created_by, created_at, updated_by, updated_at, deleted_by, deleted_at, organization_id) VALUES ('2f418992-1bdd-4900-baf0-8e3222070436', 'Grupos (ida y vuelta) + eliminatoria (ida y vuelta)', 'Fase de grupos (4 grupos, clasifican 2 por grupo) donde cada pareja de equipos se enfrenta dos veces, una como local y otra como visitante; luego eliminatoria a ida y vuelta.', 'GROUPS_KNOCKOUT', true, 3, 1, 0, 'GOAL_DIFFERENCE,GOALS_FOR', NULL, 4, 2, NULL, true, false, NULL, NULL, NULL, NULL, '2026-11-22 11:44:04', NULL, '2026-11-22 11:44:04', NULL, NULL, NULL);
INSERT INTO events_formats (id, name, description, structure, round_trip, points_for_win, points_for_draw, points_for_loss, tiebreakers, swiss_rounds, group_count, teams_advancing_per_group, playoff_teams, knockout_round_trip, third_place_match, grand_final_reset, description_translation_key, name_translation_key, created_by, created_at, updated_by, updated_at, deleted_by, deleted_at, organization_id) VALUES ('353b6f08-edd7-48d4-a06b-fe5820e161f8', 'Liga - solo ida', 'Todos los equipos se enfrentan una sola vez y gana quien más puntos suma.', 'ROUND_ROBIN', false, 3, 1, 0, 'GOAL_DIFFERENCE,GOALS_FOR', NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, '2026-11-22 11:44:04', NULL, '2026-11-22 11:44:04', NULL, NULL, NULL);
INSERT INTO events_formats (id, name, description, structure, round_trip, points_for_win, points_for_draw, points_for_loss, tiebreakers, swiss_rounds, group_count, teams_advancing_per_group, playoff_teams, knockout_round_trip, third_place_match, grand_final_reset, description_translation_key, name_translation_key, created_by, created_at, updated_by, updated_at, deleted_by, deleted_at, organization_id) VALUES ('bfc6eb40-0993-47e1-b428-7b542f52673a', 'Grupos (solo ida) + eliminatoria (ida y vuelta)', 'Fase de grupos (4 grupos, clasifican 2 por grupo) donde cada pareja de equipos se enfrenta una sola vez; luego eliminatoria a ida y vuelta.', 'GROUPS_KNOCKOUT', false, 3, 1, 0, 'GOAL_DIFFERENCE,GOALS_FOR', NULL, 4, 2, NULL, true, false, NULL, NULL, NULL, NULL, '2026-11-22 11:44:04', NULL, '2026-11-22 11:44:04', NULL, NULL, NULL);
INSERT INTO events_formats (id, name, description, structure, round_trip, points_for_win, points_for_draw, points_for_loss, tiebreakers, swiss_rounds, group_count, teams_advancing_per_group, playoff_teams, knockout_round_trip, third_place_match, grand_final_reset, description_translation_key, name_translation_key, created_by, created_at, updated_by, updated_at, deleted_by, deleted_at, organization_id) VALUES ('78b19fd3-03bc-4c3b-bb5f-44d343bf9f8d', 'Eliminación directa - partido único + tercer puesto', 'Quien pierde queda eliminado y los ganadores avanzan de ronda hasta la final. Cada cruce se juega a partido único, con partido por el tercer puesto.', 'KNOCKOUT', NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, false, true, NULL, NULL, NULL, NULL, '2026-11-22 11:44:04', NULL, '2026-11-22 11:44:04', NULL, NULL, NULL);
INSERT INTO events_formats (id, name, description, structure, round_trip, points_for_win, points_for_draw, points_for_loss, tiebreakers, swiss_rounds, group_count, teams_advancing_per_group, playoff_teams, knockout_round_trip, third_place_match, grand_final_reset, description_translation_key, name_translation_key, created_by, created_at, updated_by, updated_at, deleted_by, deleted_at, organization_id) VALUES ('e06f7cc3-1f9a-4941-942d-e9e2792290c3', 'Liga (solo ida) + playoffs (partido único) + tercer puesto', 'Todos los equipos se enfrentan una sola vez y los 4 mejores pasan a playoffs, que se juegan a partido único, con partido por el tercer puesto.', 'LEAGUE_KNOCKOUT', false, 3, 1, 0, 'GOAL_DIFFERENCE,GOALS_FOR', NULL, NULL, NULL, 4, false, true, NULL, NULL, NULL, NULL, '2026-11-22 11:44:04', NULL, '2026-11-22 11:44:04', NULL, NULL, NULL);
INSERT INTO events_formats (id, name, description, structure, round_trip, points_for_win, points_for_draw, points_for_loss, tiebreakers, swiss_rounds, group_count, teams_advancing_per_group, playoff_teams, knockout_round_trip, third_place_match, grand_final_reset, description_translation_key, name_translation_key, created_by, created_at, updated_by, updated_at, deleted_by, deleted_at, organization_id) VALUES ('e30353f7-5465-4b8e-8d17-082d6c87ed81', 'Doble eliminación - partido único', 'Un equipo queda eliminado al perder dos veces: quien pierde la primera pasa a la llave de perdedores. Cada cruce se juega a partido único; la final se juega una sola vez.', 'DOUBLE_ELIMINATION', NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, false, NULL, false, NULL, NULL, NULL, '2026-11-22 11:44:04', NULL, '2026-11-22 11:44:04', NULL, NULL, NULL);
INSERT INTO events_formats (id, name, description, structure, round_trip, points_for_win, points_for_draw, points_for_loss, tiebreakers, swiss_rounds, group_count, teams_advancing_per_group, playoff_teams, knockout_round_trip, third_place_match, grand_final_reset, description_translation_key, name_translation_key, created_by, created_at, updated_by, updated_at, deleted_by, deleted_at, organization_id) VALUES ('b8f6aa66-446d-47bc-b447-103ef6289789', 'Eliminación directa - ida y vuelta', 'Quien pierde queda eliminado y los ganadores avanzan de ronda hasta la final. Cada cruce se juega a ida y vuelta.', 'KNOCKOUT', NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, true, false, NULL, NULL, NULL, NULL, '2026-11-22 11:44:04', NULL, '2026-11-22 11:44:04', NULL, NULL, NULL);
INSERT INTO events_formats (id, name, description, structure, round_trip, points_for_win, points_for_draw, points_for_loss, tiebreakers, swiss_rounds, group_count, teams_advancing_per_group, playoff_teams, knockout_round_trip, third_place_match, grand_final_reset, description_translation_key, name_translation_key, created_by, created_at, updated_by, updated_at, deleted_by, deleted_at, organization_id) VALUES ('cf55c922-f1a0-483d-b848-56f29cb66b03', 'Sistema suizo + playoffs (ida y vuelta)', 'Los equipos juegan 5 rondas suizas y los 4 mejores pasan a playoffs, que se juegan a ida y vuelta.', 'SWISS_KNOCKOUT', NULL, 3, 1, 0, 'OPPONENTS_POINTS,GOAL_DIFFERENCE,GOALS_FOR', 5, NULL, NULL, 4, true, false, NULL, NULL, NULL, NULL, '2026-11-22 11:44:04', NULL, '2026-11-22 11:44:04', NULL, NULL, NULL);
INSERT INTO events_formats (id, name, description, structure, round_trip, points_for_win, points_for_draw, points_for_loss, tiebreakers, swiss_rounds, group_count, teams_advancing_per_group, playoff_teams, knockout_round_trip, third_place_match, grand_final_reset, description_translation_key, name_translation_key, created_by, created_at, updated_by, updated_at, deleted_by, deleted_at, organization_id) VALUES ('dd17a12f-cf92-4f5b-a879-5048d9904f09', 'Grupos (solo ida) + eliminatoria (ida y vuelta) + tercer puesto', 'Fase de grupos (4 grupos, clasifican 2 por grupo) donde cada pareja de equipos se enfrenta una sola vez; luego eliminatoria a ida y vuelta, con partido por el tercer puesto.', 'GROUPS_KNOCKOUT', false, 3, 1, 0, 'GOAL_DIFFERENCE,GOALS_FOR', NULL, 4, 2, NULL, true, true, NULL, NULL, NULL, NULL, '2026-11-22 11:44:04', NULL, '2026-11-22 11:44:04', NULL, NULL, NULL);

-- billing_plans
INSERT INTO billing_plans (id, created_at, created_by, deleted_at, deleted_by, updated_at, updated_by, currency, description, name, period_days, price_cents, tier) VALUES ('0d0a1a97-0481-41d1-b53b-6646a5175d06', '2026-12-15 19:47:05', NULL, NULL, NULL, '2026-12-15 19:47:05', NULL, 'USD', NULL, NULL, 30, 0, 'FREE');
INSERT INTO billing_plans (id, created_at, created_by, deleted_at, deleted_by, updated_at, updated_by, currency, description, name, period_days, price_cents, tier) VALUES ('fc6d75de-68c8-4a6a-80e8-8e2b43ba2664', '2026-12-15 19:47:05', NULL, NULL, NULL, '2026-12-15 19:47:05', NULL, 'USD', NULL, NULL, 30, 1500, 'PRO');
INSERT INTO billing_plans (id, created_at, created_by, deleted_at, deleted_by, updated_at, updated_by, currency, description, name, period_days, price_cents, tier) VALUES ('88db428f-7c24-49c6-896d-870dd4b6580b', '2026-12-16 22:15:47', NULL, NULL, NULL, '2026-12-16 22:15:47', NULL, 'USD', NULL, NULL, 30, 800, 'BASIC');
INSERT INTO billing_plans (id, created_at, created_by, deleted_at, deleted_by, updated_at, updated_by, currency, description, name, period_days, price_cents, tier) VALUES ('fce0a9c1-3a74-4190-811d-c1d367cf56e1', '2026-12-16 22:15:47', NULL, NULL, NULL, '2026-12-16 22:15:47', NULL, 'USD', NULL, NULL, 30, 3500, 'LEAGUE');

-- billing_plan_limits
INSERT INTO billing_plan_limits (plan_id, limit_value, feature) VALUES ('0d0a1a97-0481-41d1-b53b-6646a5175d06', 1, 'MAX_ACTIVE_EVENTS');
INSERT INTO billing_plan_limits (plan_id, limit_value, feature) VALUES ('0d0a1a97-0481-41d1-b53b-6646a5175d06', 8, 'MAX_TEAMS_PER_EVENT');
INSERT INTO billing_plan_limits (plan_id, limit_value, feature) VALUES ('88db428f-7c24-49c6-896d-870dd4b6580b', 3, 'MAX_ACTIVE_EVENTS');
INSERT INTO billing_plan_limits (plan_id, limit_value, feature) VALUES ('88db428f-7c24-49c6-896d-870dd4b6580b', 16, 'MAX_TEAMS_PER_EVENT');
INSERT INTO billing_plan_limits (plan_id, limit_value, feature) VALUES ('88db428f-7c24-49c6-896d-870dd4b6580b', 2, 'MAX_SPORT_COMPLEXES');
INSERT INTO billing_plan_limits (plan_id, limit_value, feature) VALUES ('88db428f-7c24-49c6-896d-870dd4b6580b', 2, 'MAX_ADMINISTRATORS');
INSERT INTO billing_plan_limits (plan_id, limit_value, feature) VALUES ('0d0a1a97-0481-41d1-b53b-6646a5175d06', 1, 'MAX_SPORT_COMPLEXES');
INSERT INTO billing_plan_limits (plan_id, limit_value, feature) VALUES ('0d0a1a97-0481-41d1-b53b-6646a5175d06', 1, 'MAX_ADMINISTRATORS');
INSERT INTO billing_plan_limits (plan_id, limit_value, feature) VALUES ('fc6d75de-68c8-4a6a-80e8-8e2b43ba2664', 10, 'MAX_ACTIVE_EVENTS');
INSERT INTO billing_plan_limits (plan_id, limit_value, feature) VALUES ('fc6d75de-68c8-4a6a-80e8-8e2b43ba2664', 32, 'MAX_TEAMS_PER_EVENT');
INSERT INTO billing_plan_limits (plan_id, limit_value, feature) VALUES ('fc6d75de-68c8-4a6a-80e8-8e2b43ba2664', 5, 'MAX_SPORT_COMPLEXES');
INSERT INTO billing_plan_limits (plan_id, limit_value, feature) VALUES ('fc6d75de-68c8-4a6a-80e8-8e2b43ba2664', 5, 'MAX_ADMINISTRATORS');

-- billing_plan_capabilities
INSERT INTO billing_plan_capabilities (plan_id, capability) VALUES ('88db428f-7c24-49c6-896d-870dd4b6580b', 'ADVANCED_FORMATS');
INSERT INTO billing_plan_capabilities (plan_id, capability) VALUES ('88db428f-7c24-49c6-896d-870dd4b6580b', 'EXPORT_REPORTS');
INSERT INTO billing_plan_capabilities (plan_id, capability) VALUES ('fce0a9c1-3a74-4190-811d-c1d367cf56e1', 'ADVANCED_FORMATS');
INSERT INTO billing_plan_capabilities (plan_id, capability) VALUES ('fce0a9c1-3a74-4190-811d-c1d367cf56e1', 'EXPORT_REPORTS');
INSERT INTO billing_plan_capabilities (plan_id, capability) VALUES ('fc6d75de-68c8-4a6a-80e8-8e2b43ba2664', 'ADVANCED_FORMATS');
INSERT INTO billing_plan_capabilities (plan_id, capability) VALUES ('fc6d75de-68c8-4a6a-80e8-8e2b43ba2664', 'EXPORT_REPORTS');

-- billing_plan_term_prices
INSERT INTO billing_plan_term_prices (plan_id, term, price_cents) VALUES ('88db428f-7c24-49c6-896d-870dd4b6580b', 'QUARTERLY', 2200);
INSERT INTO billing_plan_term_prices (plan_id, term, price_cents) VALUES ('88db428f-7c24-49c6-896d-870dd4b6580b', 'SEMIANNUAL', 4200);
INSERT INTO billing_plan_term_prices (plan_id, term, price_cents) VALUES ('88db428f-7c24-49c6-896d-870dd4b6580b', 'ANNUAL', 8000);
INSERT INTO billing_plan_term_prices (plan_id, term, price_cents) VALUES ('fce0a9c1-3a74-4190-811d-c1d367cf56e1', 'QUARTERLY', 9500);
INSERT INTO billing_plan_term_prices (plan_id, term, price_cents) VALUES ('fce0a9c1-3a74-4190-811d-c1d367cf56e1', 'SEMIANNUAL', 18000);
INSERT INTO billing_plan_term_prices (plan_id, term, price_cents) VALUES ('fce0a9c1-3a74-4190-811d-c1d367cf56e1', 'ANNUAL', 35000);
INSERT INTO billing_plan_term_prices (plan_id, term, price_cents) VALUES ('fc6d75de-68c8-4a6a-80e8-8e2b43ba2664', 'QUARTERLY', 4100);
INSERT INTO billing_plan_term_prices (plan_id, term, price_cents) VALUES ('fc6d75de-68c8-4a6a-80e8-8e2b43ba2664', 'SEMIANNUAL', 7800);
INSERT INTO billing_plan_term_prices (plan_id, term, price_cents) VALUES ('fc6d75de-68c8-4a6a-80e8-8e2b43ba2664', 'ANNUAL', 15000);

-- system_settings
INSERT INTO system_settings (id, organization_id, match_wait_minutes, max_substitutions, draws_allowed, extra_time_minutes, penalties_enabled, dispute_window_hours, created_by, created_at, updated_by, updated_at, deleted_by, deleted_at) VALUES ('6bd2929f-bff4-4690-8d9e-32207805efb9', NULL, 15, 5, true, 0, false, 48, NULL, '2026-11-22 11:44:06', NULL, '2026-11-22 11:44:06', NULL, NULL);
