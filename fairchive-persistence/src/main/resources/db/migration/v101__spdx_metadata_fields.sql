ALTER TABLE license ADD COLUMN spdx_full_name varchar(255);
ALTER TABLE license ADD COLUMN spdx_identifier varchar(255);
ALTER TABLE license ADD COLUMN spdx_url varchar(255);
ALTER TABLE license ADD COLUMN spdx_other_web_page varchar(255);

UPDATE license SET
    spdx_full_name='Creative Commons Zero v1.0 Universal',
    spdx_identifier='CC0-1.0',
    spdx_url='https://spdx.org/licenses/CC0-1.0',
    spdx_other_web_page='https://creativecommons.org/publicdomain/zero/1.0/legalcode'
WHERE id = 1;

UPDATE license SET
    spdx_full_name='Creative Commons Attribution 4.0 International',
    spdx_identifier='CC-BY-4.0',
    spdx_url='https://spdx.org/licenses/CC-BY-4.0',
    spdx_other_web_page='https://creativecommons.org/licenses/by/4.0/legalcode'
WHERE id = 2;

UPDATE license SET
    spdx_full_name='Creative Commons Attribution Share Alike 4.0 International',
    spdx_identifier='CC-BY-SA-4.0',
    spdx_url='https://spdx.org/licenses/CC-BY-SA-4.0',
    spdx_other_web_page='https://creativecommons.org/licenses/by-sa/4.0/legalcode'
WHERE id = 3;

UPDATE license SET
    spdx_full_name='Creative Commons Attribution Non Commercial 4.0 International',
    spdx_identifier='CC-BY-NC-4.0',
    spdx_url='https://spdx.org/licenses/CC-BY-NC-4.0',
    spdx_other_web_page='https://creativecommons.org/licenses/by-nc/4.0/legalcode'
WHERE id = 4;

UPDATE license SET
    spdx_full_name='Creative Commons Attribution No Derivatives 4.0 International',
    spdx_identifier='CC-BY-ND-4.0',
    spdx_url='https://spdx.org/licenses/CC-BY-ND-4.0',
    spdx_other_web_page='https://creativecommons.org/licenses/by-nd/4.0/legalcode'
WHERE id = 5;

UPDATE license SET
    spdx_full_name='Creative Commons Attribution Non Commercial Share Alike 4.0 International',
    spdx_identifier='CC-BY-NC-SA-4.0',
    spdx_url='https://spdx.org/licenses/CC-BY-NC-SA-4.0',
    spdx_other_web_page='https://creativecommons.org/licenses/by-nc-sa/4.0/legalcode'
WHERE id = 6;

UPDATE license SET
    spdx_full_name='Creative Commons Attribution Non Commercial No Derivatives 4.0 International',
    spdx_identifier='CC-BY-NC-ND-4.0',
    spdx_url='https://spdx.org/licenses/CC-BY-NC-ND-4.0',
    spdx_other_web_page='https://creativecommons.org/licenses/by-nc-nd/4.0/legalcode'
WHERE id = 7;

UPDATE license SET
    spdx_full_name='Apache License 2.0',
    spdx_identifier='Apache-2.0',
    spdx_url='https://spdx.org/licenses/Apache-2.0',
    spdx_other_web_page='https://www.apache.org/licenses/LICENSE-2.0'
WHERE id = 8;

UPDATE license SET
    spdx_full_name='BSD 3-Clause "New" or "Revised" License',
    spdx_identifier='BSD-3-Clause',
    spdx_url='https://spdx.org/licenses/BSD-3-Clause',
    spdx_other_web_page='https://opensource.org/licenses/BSD-3-Clause'
WHERE id = 9;

UPDATE license SET
    spdx_full_name='GNU General Public License v3.0 only',
    spdx_identifier='GPL-3.0-only',
    spdx_url='https://spdx.org/licenses/GPL-3.0-only',
    spdx_other_web_page='https://www.gnu.org/licenses/gpl-3.0-standalone.html'
WHERE id = 10;

UPDATE license SET
    spdx_full_name='GNU Lesser General Public License v3.0 only',
    spdx_identifier='LGPL-3.0-only',
    spdx_url='https://spdx.org/licenses/LGPL-3.0-only',
    spdx_other_web_page='https://www.gnu.org/licenses/lgpl-3.0-standalone.html'
WHERE id = 11;

UPDATE license SET
    spdx_full_name='GNU Affero General Public License v3.0 only',
    spdx_identifier='AGPL-3.0-only',
    spdx_url='https://spdx.org/licenses/AGPL-3.0-only',
    spdx_other_web_page='https://www.gnu.org/licenses/agpl-3.0-standalone.html'
WHERE id = 12;

UPDATE license SET
    spdx_full_name='MIT License',
    spdx_identifier='MIT',
    spdx_url='https://spdx.org/licenses/MIT',
    spdx_other_web_page='https://opensource.org/licenses/MIT'
WHERE id = 13;

UPDATE license SET
    spdx_full_name='Open Data Commons Open Database License v1.0',
    spdx_identifier='ODbL-1.0',
    spdx_url='https://spdx.org/licenses/ODbL-1.0',
    spdx_other_web_page='https://opendatacommons.org/licenses/odbl/1-0/'
WHERE id = 14;
