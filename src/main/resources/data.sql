INSERT INTO branch (Branch_Name)
SELECT 'Information Technology'
WHERE NOT EXISTS (SELECT 1 FROM branch WHERE Branch_Name = 'Information Technology');

INSERT INTO branch (Branch_Name)
SELECT 'Computer Engineering'
WHERE NOT EXISTS (SELECT 1 FROM branch WHERE Branch_Name = 'Computer Engineering');

INSERT INTO branch (Branch_Name)
SELECT 'Automobile Engineering'
WHERE NOT EXISTS (SELECT 1 FROM branch WHERE Branch_Name = 'Automobile Engineering');

INSERT INTO branch (Branch_Name)
SELECT 'Elec. & Comm. Engg.'
WHERE NOT EXISTS (SELECT 1 FROM branch WHERE Branch_Name = 'Elec. & Comm. Engg.');

INSERT INTO branch (Branch_Name)
SELECT 'Mechanical Engineering'
WHERE NOT EXISTS (SELECT 1 FROM branch WHERE Branch_Name = 'Mechanical Engineering');

INSERT INTO passout_year (Passout_yr)
SELECT '2001'
WHERE NOT EXISTS (SELECT 1 FROM passout_year WHERE Passout_yr = '2001');

INSERT INTO passout_year (Passout_yr)
SELECT '2002'
WHERE NOT EXISTS (SELECT 1 FROM passout_year WHERE Passout_yr = '2002');

INSERT INTO passout_year (Passout_yr)
SELECT '2003'
WHERE NOT EXISTS (SELECT 1 FROM passout_year WHERE Passout_yr = '2003');

INSERT INTO passout_year (Passout_yr)
SELECT '2004'
WHERE NOT EXISTS (SELECT 1 FROM passout_year WHERE Passout_yr = '2004');

INSERT INTO passout_year (Passout_yr)
SELECT '2005'
WHERE NOT EXISTS (SELECT 1 FROM passout_year WHERE Passout_yr = '2005');

INSERT INTO passout_year (Passout_yr)
SELECT '2006'
WHERE NOT EXISTS (SELECT 1 FROM passout_year WHERE Passout_yr = '2006');

INSERT INTO passout_year (Passout_yr)
SELECT '2007'
WHERE NOT EXISTS (SELECT 1 FROM passout_year WHERE Passout_yr = '2007');

INSERT INTO passout_year (Passout_yr)
SELECT '2008'
WHERE NOT EXISTS (SELECT 1 FROM passout_year WHERE Passout_yr = '2008');

INSERT INTO passout_year (Passout_yr)
SELECT '2009'
WHERE NOT EXISTS (SELECT 1 FROM passout_year WHERE Passout_yr = '2009');

INSERT INTO passout_year (Passout_yr)
SELECT '2010'
WHERE NOT EXISTS (SELECT 1 FROM passout_year WHERE Passout_yr = '2010');

INSERT INTO passout_year (Passout_yr)
SELECT '2011'
WHERE NOT EXISTS (SELECT 1 FROM passout_year WHERE Passout_yr = '2011');

INSERT INTO passout_year (Passout_yr)
SELECT '2012'
WHERE NOT EXISTS (SELECT 1 FROM passout_year WHERE Passout_yr = '2012');

INSERT INTO passout_year (Passout_yr)
SELECT '2013'
WHERE NOT EXISTS (SELECT 1 FROM passout_year WHERE Passout_yr = '2013');

INSERT INTO passout_year (Passout_yr)
SELECT '2014'
WHERE NOT EXISTS (SELECT 1 FROM passout_year WHERE Passout_yr = '2014');

INSERT INTO passout_year (Passout_yr)
SELECT '2015'
WHERE NOT EXISTS (SELECT 1 FROM passout_year WHERE Passout_yr = '2015');

INSERT INTO permision (perm_Name)
SELECT 'public'
WHERE NOT EXISTS (SELECT 1 FROM permision WHERE perm_Name = 'public');

INSERT INTO permision (perm_Name)
SELECT 'batch'
WHERE NOT EXISTS (SELECT 1 FROM permision WHERE perm_Name = 'batch');

INSERT INTO permision (perm_Name)
SELECT 'year'
WHERE NOT EXISTS (SELECT 1 FROM permision WHERE perm_Name = 'year');

INSERT INTO permision (perm_Name)
SELECT 'branch'
WHERE NOT EXISTS (SELECT 1 FROM permision WHERE perm_Name = 'branch');

INSERT INTO permision (perm_Name)
SELECT 'private'
WHERE NOT EXISTS (SELECT 1 FROM permision WHERE perm_Name = 'private');

INSERT INTO degree_type (degree_Type)
SELECT 'B.E'
WHERE NOT EXISTS (SELECT 1 FROM degree_type WHERE degree_Type = 'B.E');

INSERT INTO degree_type (degree_Type)
SELECT 'M.E'
WHERE NOT EXISTS (SELECT 1 FROM degree_type WHERE degree_Type = 'M.E');

INSERT INTO degree_type (degree_Type)
SELECT 'other'
WHERE NOT EXISTS (SELECT 1 FROM degree_type WHERE degree_Type = 'other');

INSERT INTO hobbies (hob_name)
SELECT 'Reading'
WHERE NOT EXISTS (SELECT 1 FROM hobbies WHERE hob_name = 'Reading');

INSERT INTO hobbies (hob_name)
SELECT 'Sleeping'
WHERE NOT EXISTS (SELECT 1 FROM hobbies WHERE hob_name = 'Sleeping');

INSERT INTO hobbies (hob_name)
SELECT 'Traveling'
WHERE NOT EXISTS (SELECT 1 FROM hobbies WHERE hob_name = 'Traveling');
