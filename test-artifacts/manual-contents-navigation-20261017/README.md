手冊目錄跳轉修正（未發布）

原因：Minecraft26.3左鍵常數為1；原判斷仍為0。改用InputConstants.MOUSE_BUTTON_LEFT，並保護唯讀手冊目錄。

驗證：原生左鍵baseline實際失敗；修正後JUnit、assemble、production ClientGameTest正常退出0。覆蓋4頁目錄、113虛擬頁、繁中、右鍵不跳頁、唯讀零封包/遠端更新、原生一般書連結。既有三JVM owner-UI相容性退出0（不是手冊專用relay測試）。

已知既有版面問題：Contents/目錄按鈕與左頁頁碼重疊，未修改。正式Core .23 JAR保持不變；附檔僅本機測試候選。
