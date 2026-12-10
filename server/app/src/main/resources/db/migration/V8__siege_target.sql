-- Building that surviving trebuchets of an attack aim at (null: the Keep).
ALTER TABLE movements ADD COLUMN siege_target VARCHAR(20);
