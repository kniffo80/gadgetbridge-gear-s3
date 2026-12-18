/*  This file is part of Gadgetbridge.

    Gadgetbridge is free software: you can redistribute it and/or modify
    it under the terms of the GNU Affero General Public License as published
    by the Free Software Foundation, either version 3 of the License, or
    (at your option) any later version.

    Gadgetbridge is distributed in the hope that it will be useful,
    but WITHOUT ANY WARRANTY; without even the implied warranty of
    MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
    GNU Affero General Public License for more details.

    You should have received a copy of the GNU Affero General Public License
    along with this program.  If not, see <https://www.gnu.org/licenses/>. */
package nodomain.freeyourgadget.gadgetbridge.database.schema;

import android.database.sqlite.SQLiteDatabase;

import nodomain.freeyourgadget.gadgetbridge.database.DBUpdateScript;

/**
 * The Gear S3 fork used schema version 152 for its own tables before it merged upstream, whose
 * 152 step adds a column. A database coming from the fork is already at 152 and would skip that
 * step, so it runs again here. It checks for the column first, so it is a no-op elsewhere.
 */
public class GadgetbridgeUpdate_166 implements DBUpdateScript {
    @Override
    public void upgradeSchema(final SQLiteDatabase db) {
        new GadgetbridgeUpdate_152().upgradeSchema(db);
    }

    @Override
    public void downgradeSchema(final SQLiteDatabase db) {
    }
}
