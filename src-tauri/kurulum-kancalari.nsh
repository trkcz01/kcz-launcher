; KÇZ Launcher kurulum kancaları (tauri.conf.json > bundle.windows.nsis.installerHooks)
;
; Eski kcz-launcher.exe başka bir program tarafından tutulursa (ör. kapanmış launcher işlemini bırakmayan
; klavye/fare yazılımları) üstüne yazılamaz: kurulum "dosya yazılamadı" der, güncelleme yarım kalır.
; Kullanımdaki bir exe'nin adı yine de değiştirilebildiği için önce eskisinin adı değiştirilir, yenisi
; boşalan yere yazılır. Eski kopyalar bir sonraki kurulumda / launcher açılışında (kilit kalktıysa) silinir.
;
; Bu kanca Tauri'nin "uygulama açık mı" denetiminden ÖNCE çalışır; o denetim exe'yi yolundan bulduğu için
; adı değiştikten sonra açık launcher'ı göremez. Bu yüzden aynı denetim burada, ad değişmeden önce yapılır.

!macro NSIS_HOOK_PREINSTALL
  !insertmacro CheckIfAppIsRunning "$INSTDIR\${MAINBINARYNAME}.exe" "${PRODUCTNAME}"
  Delete "$INSTDIR\${MAINBINARYNAME}.eski*.exe"
  ; Kilit yoksa eskisi direkt silinir; silinemediyse (kilitli) adı değiştirilir
  Delete "$INSTDIR\${MAINBINARYNAME}.exe"
  IfFileExists "$INSTDIR\${MAINBINARYNAME}.exe" 0 kcz_eski_bitti
    Push $R9
    StrCpy $R9 0
    kcz_eski_dene:
      IntOp $R9 $R9 + 1
      IntCmp $R9 50 kcz_eski_birak 0 kcz_eski_birak
      IfFileExists "$INSTDIR\${MAINBINARYNAME}.eski$R9.exe" kcz_eski_dene
      ClearErrors
      Rename "$INSTDIR\${MAINBINARYNAME}.exe" "$INSTDIR\${MAINBINARYNAME}.eski$R9.exe"
    kcz_eski_birak:
    Pop $R9
  kcz_eski_bitti:
!macroend

!macro NSIS_HOOK_PREUNINSTALL
  Delete "$INSTDIR\${MAINBINARYNAME}.eski*.exe"
!macroend

; Windows simgeleri önbellekte tutar: güncellemeden sonra görev çubuğunda ve masaüstünde eski logo kalmasın
!macro NSIS_HOOK_POSTINSTALL
  System::Call 'shell32::SHChangeNotify(i 0x08000000, i 0x1000, p 0, p 0)'
  nsExec::Exec '"$SYSDIR\ie4uinit.exe" -show'
  Pop $0
!macroend
