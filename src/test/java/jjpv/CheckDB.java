package jjpv;

import java.io.FileInputStream;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.sql.Connection;
import java.sql.Date;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;

@Disabled
public class CheckDB {
	private Connection conn;
	private String inFile = "C:/Users/Marc/Desktop/test_in.jpg";
	private String outFile = "C:/Users/Marc/Desktop/test_out.jpg";

	@BeforeEach
	public void setup() throws Exception {
		Class.forName("org.postgresql.Driver");
		conn = DriverManager.getConnection("jdbc:postgresql://localhost:5432/ltc", "ltc", "ltc");
	}

	@AfterEach
	public void close() throws Exception {
		conn.close();
	}

	@Disabled("old")
	@Test
	public void test() throws Exception {
		Class.forName("org.postgresql.Driver");
		Connection conn = DriverManager.getConnection("jdbc:postgresql://localhost:5432/ltc", "ltc", "ltc");
		Statement stmt = conn.createStatement();
		ResultSet rs = stmt.executeQuery("select * from ltc.test_table");
		// ResultSetWrapper r = new ResultSetWrapper(rs);
		// System.out.println(r.columnNamesTypes);
		stmt.close();
		conn.close();
	}

	private void copyToDb() throws Exception {
		Date now = new Date(System.currentTimeMillis());
		PreparedStatement pstmt = conn.prepareStatement(
				"insert into ltc.longtermcache (uri, created, accessed, content) values (?, ?, ?, ?)");
		pstmt.setString(1, "Test");
		pstmt.setDate(2, now);
		pstmt.setDate(3, now);
		pstmt.setBinaryStream(4, new FileInputStream(inFile));
		int n = pstmt.executeUpdate();
		Assertions.assertEquals(1, n);
		pstmt.close();
	}

	private void readFromDb() throws Exception {
		PreparedStatement pstmt = conn.prepareStatement("select content from ltc.longtermcache where uri = ?");
		pstmt.setString(1, "Test");
		ResultSet rs = pstmt.executeQuery();
		Assertions.assertTrue(rs.next());
		InputStream istr = rs.getBinaryStream(1);
		Files.copy(istr, Paths.get(outFile), StandardCopyOption.REPLACE_EXISTING);
		rs.close();
		pstmt.close();
	}

	private void deleteFromDb() throws Exception {
		PreparedStatement pstmt = conn.prepareStatement("delete from ltc.longtermcache where uri = ?");
		pstmt.setString(1, "Test");
		int n = pstmt.executeUpdate();
		Assertions.assertEquals(1, n);
	}

	@Disabled("not suitable for build process")
	@Test
	public void testDbInOut() throws Exception {
		copyToDb();
		readFromDb();
		deleteFromDb();
	}
}
