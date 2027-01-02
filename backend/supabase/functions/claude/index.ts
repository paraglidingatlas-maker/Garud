// Step 28: the Claude connector. A Model Context Protocol server for Garud, as a Supabase Edge Function.
//
// A pilot adds this function's URL in Claude (Settings, Connectors, Add custom connector), signs in to Garud and
// approves. Claude then holds a token from Supabase Auth's OAuth 2.1 server for that pilot. Every tool here calls one
// database function, claude_read, as that pilot: it reads, it never writes, and it answers "claude_off" until the
// pilot has switched on "Let Claude read my flights" in the app. See backend/supabase/schema.sql, "Step 28".
//
// Deploy with verify_jwt off: the function checks the token itself, and the first, unsigned request must reach it so
// that it can say where to sign in.
import 'jsr:@supabase/functions-js/edge-runtime.d.ts'

import { createMcpHandler, McpServer } from 'npm:@modelcontextprotocol/server@^2.0.0'
import { pipeline } from 'npm:@supabase/middleware@1'
import { withOAuthProtectedResource, withSupabase } from 'npm:@supabase/server@1'
import { z } from 'npm:zod@^4.3.6'

const OFF =
  'The pilot has not let Claude read their flights yet. In the Garud app: Account, then switch on "Let Claude read my flights". ' +
  'Flights appear here once the phone has sent them (on Wi-Fi, a minute or two).'

const WORDS: Record<string, string> = {
  claude_off: OFF,
  not_signed_in: 'The sign-in to Garud is no longer valid. Disconnect Garud in Claude and connect it again.',
  no_flight: 'There is no flight with that id among the flights the pilot shares. Use list_flights to find ids.',
  bad_input: 'One of the arguments is not valid.',
}

const NOTE =
  'Figures are from the pilot\'s own recordings in Garud. Heights in metres, distances in km, durations in seconds, ' +
  'climb in m/s, dates in the pilot\'s local time. A flight may be imported from another instrument ("imported": true). ' +
  'Body data (pulse, stress) is present only if the pilot chose to share it. Garud is an aid: never present these ' +
  'figures as a judgement of whether a flight or a decision was safe.'

Deno.serve(
  pipeline(
    // 1. Tell Claude where to sign in. 2. Check the pilot's token and make a client that acts as that pilot.
    [withOAuthProtectedResource(), withSupabase({ auth: 'user' })],
    async (req, { supabase }) => {
      const read = async (what: string, args: Record<string, unknown>) => {
        const clean = Object.fromEntries(Object.entries(args).filter(([, v]) => v !== undefined && v !== null))
        const { data, error } = await supabase.rpc('claude_read', { p_what: what, p_args: clean })
        if (error) {
          return { content: [{ type: 'text' as const, text: WORDS[error.message] ?? 'Garud could not answer: ' + error.message }], isError: true }
        }
        return { content: [{ type: 'text' as const, text: JSON.stringify(data) }] }
      }
      const readOnly = { readOnlyHint: true, destructiveHint: false, idempotentHint: true, openWorldHint: false }

      const handler = createMcpHandler(() => {
        const server = new McpServer(
          { name: 'garud', title: 'Garud flight companion', version: '0.1.0' },
          { instructions: 'Read-only access to a paraglider pilot\'s own flights recorded with Garud. Start with get_profile. ' + NOTE }
        )

        server.registerTool(
          'get_profile',
          {
            title: 'Pilot profile and currency',
            description:
              'The pilot\'s profile (level, wing, units), totals (flights, hours, km), first and last flight, days since the ' +
              'last flight and how much was flown in the last 30, 90 and 365 days. Start here. ' + NOTE,
            inputSchema: z.object({}),
            annotations: readOnly,
          },
          () => read('profile', {})
        )

        server.registerTool(
          'list_flights',
          {
            title: 'List flights',
            description:
              'The pilot\'s flights, newest first unless sorted: id, date, duration, distance, site, highest point, ' +
              'cross-country score. Filter by year, by part of the site name, by time or by distance. Returns "total" ' +
              'and one page; ask again with "offset" for more.',
            inputSchema: z.object({
              year: z.string().regex(/^\d{4}$/).optional().describe('Only this year, e.g. "2026"'),
              site: z.string().max(80).optional().describe('Part of the site name, any case'),
              from_ms: z.number().int().optional().describe('Flights that started at or after this time, epoch milliseconds'),
              to_ms: z.number().int().optional().describe('Flights that started at or before this time, epoch milliseconds'),
              min_km: z.number().min(0).optional().describe('Only flights of at least this distance, km'),
              sort: z.enum(['date', 'distance', 'duration']).optional().describe('date (newest first), distance or duration (largest first)'),
              limit: z.number().int().min(1).max(200).optional().describe('Flights a page, 50 unless given'),
              offset: z.number().int().min(0).optional(),
            }),
            annotations: readOnly,
          },
          (a) => read('flights', a)
        )

        server.registerTool(
          'get_flight',
          {
            title: 'One flight in full',
            description:
              'Everything Garud shares about one flight: figures, thermals and glides, wind, the cross-country score, ' +
              'the task if one was flown, Garud\'s findings and key moments, the pilot\'s own note and rating, and body ' +
              'data if shared. Take the id from list_flights.',
            inputSchema: z.object({ id: z.string().min(1).max(64).describe('The flight id from list_flights') }),
            annotations: readOnly,
          },
          (a) => read('flight', a)
        )

        server.registerTool(
          'get_stats',
          {
            title: 'Totals by year, month or site',
            description:
              'Flights, hours, km, furthest, longest, highest and best cross-country distance, grouped by year, by month ' +
              'or by site. For progress over time and for "where do I fly most".',
            inputSchema: z.object({ by: z.enum(['year', 'month', 'site']).optional().describe('year unless given') }),
            annotations: readOnly,
          },
          (a) => read('stats', a)
        )

        server.registerTool(
          'compare_flights',
          {
            title: 'Compare flights',
            description: 'Two to five flights in full, oldest first, to set side by side. Take the ids from list_flights.',
            inputSchema: z.object({ ids: z.array(z.string().min(1).max(64)).min(1).max(5) }),
            annotations: readOnly,
          },
          (a) => read('compare', a)
        )

        return server
      })

      return handler.fetch(req)
    }
  )
)
