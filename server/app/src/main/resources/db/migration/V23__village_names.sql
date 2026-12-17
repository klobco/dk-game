-- Every owned village has a name. Unowned villages taken before this change kept an empty name;
-- they get their owner's name (players can rename villages in the Keep). Names are not unique.
UPDATE villages v
SET name = left(p.name, 32)
FROM players p
WHERE p.id = v.player_id
  AND btrim(v.name) = '';
